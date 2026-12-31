(function () {
  "use strict";

  var STANDALONE = location.protocol === "file:" || location.hostname === "localhost" || location.hostname === "127.0.0.1";
  var ASSET_ORIGIN = STANDALONE ? "" : "https://appassets.androidplatform.net";
  var DEM_TILES = (STANDALONE ? "" : ASSET_ORIGIN) + "/tiles/dem/{z}/{x}/{y}.png";
  var CARTO_TILES = (STANDALONE ? "" : ASSET_ORIGIN) + "/tiles/carto/{z}/{x}/{y}.png";

  var state = {
    map: null,
    nodes: {},
    links: [],
    packets: [],
    pulses: [],
    traceroute: null,
    viewshed: null,
    showViewshed: true,
    layers: { showLinks: true, showPackets: true, showTraceroutes: true, showLabels: true, exaggeration: 1.65, privacy: false },
    camera: { lat: 42.1292, lon: -80.0851, zoom: 10.15, bearing: -22, pitch: 58 },
    paused: false,
    demo: STANDALONE,
    presentation: STANDALONE,
    branding: true,
    cartoEnabled: true,
    selectedId: null,
    quality: "auto",
    qualityScale: 1,
    lastFrame: 0,
    fpsEma: 60,
    orbit: false,
    recording: false,
    dirty: true,
    pixelRatio: 0
  };

  var three = { renderer: null, scene: null, camera: null, nodeGroup: null, linkGroup: null, packetGroup: null, ready: false };

  function post(msg) {
    try {
      if (window.TopologyHost && window.TopologyHost.postMessage) window.TopologyHost.postMessage(JSON.stringify(msg));
    } catch (e) {}
  }
  function setStatus(text) {
    var el = document.getElementById("status");
    if (el) el.textContent = text;
  }
  function setBrand(on, text) {
    state.branding = !!on;
    document.body.classList.toggle("no-brand", !state.branding);
    var el = document.getElementById("brand");
    if (el && text) el.textContent = text;
  }
  function colorForSnr(snr) {
    if (snr == null || !isFinite(snr)) return "#8AA3B5";
    var margin = snr + 17.5;
    if (margin >= 12) return "#2EE59A";
    if (margin >= 6) return "#F5B942";
    if (margin >= 3) return "#FF8A3D";
    return "#FF5A6E";
  }
  function nodeAltitude(node) {
    var ground = node.ground;
    if ((ground == null || !isFinite(ground)) && state.map && node.lat != null) {
      try { ground = state.map.queryTerrainElevation([node.lon, node.lat]); } catch (e) {}
    }
    if (ground == null || !isFinite(ground)) ground = node.alt || 200;
    return ground + (node.antennaM || 8);
  }
  function makeGlowMaterial(color, opacity) {
    return new THREE.MeshBasicMaterial({ color: color, transparent: true, opacity: opacity, depthWrite: false });
  }
  function ensureThree() {
    if (three.scene) return;
    three.scene = new THREE.Scene();
    three.nodeGroup = new THREE.Group();
    three.linkGroup = new THREE.Group();
    three.packetGroup = new THREE.Group();
    three.scene.add(three.linkGroup);
    three.scene.add(three.nodeGroup);
    three.scene.add(three.packetGroup);
  }
  function clearGroup(group) {
    while (group.children.length) {
      var child = group.children[0];
      group.remove(child);
      if (child.geometry) child.geometry.dispose();
      if (child.material) {
        if (Array.isArray(child.material)) child.material.forEach(function (m) { m.dispose(); });
        else child.material.dispose();
      }
    }
  }
  function projectNode(node, liftPx) {
    var p = state.map.project([node.lon, node.lat]);
    var zoom = state.map.getZoom();
    var stalk = (node.infra ? 22 : 14) + Math.max(0, zoom - 9) * 2.2;
    stalk *= (state.layers.exaggeration || 1.5) / 1.5;
    return { base: p, tip: new THREE.Vector3(p.x, p.y - stalk - (liftPx || 0), 0), stalk: stalk };
  }
  function rebuildNodes() {
    if (!three.nodeGroup || !state.map) return;
    clearGroup(three.nodeGroup);
    var zoom = state.map.getZoom();
    Object.keys(state.nodes).forEach(function (id) {
      var node = state.nodes[id];
      if (node.lat == null || node.lon == null) return;
      var proj = projectNode(node, 0);
      var group = new THREE.Group();
      var stem = new THREE.Mesh(
        new THREE.CylinderGeometry(1.6, 2.2, Math.max(10, proj.stalk), 10),
        makeGlowMaterial(node.self ? 0xf5b942 : node.infra ? 0x3ed6ea : 0x8fd3e0, node.stale ? 0.28 : 0.82)
      );
      stem.position.set(proj.base.x, proj.base.y - proj.stalk / 2, 0);
      group.add(stem);
      var radius = (node.self ? 9.5 : node.infra ? 7.6 : 5.8) * Math.min(1.35, 0.85 + zoom / 18);
      var glow = new THREE.Mesh(
        new THREE.SphereGeometry(radius * 1.85, 14, 12),
        makeGlowMaterial(node.self ? 0xf5b942 : 0x3ed6ea, 0.18)
      );
      glow.position.copy(proj.tip);
      group.add(glow);
      var marker = new THREE.Mesh(
        node.infra ? new THREE.OctahedronGeometry(radius, 0) : new THREE.SphereGeometry(radius, 16, 12),
        new THREE.MeshBasicMaterial({ color: node.self ? 0xf5b942 : node.favorite ? 0xb48cff : node.stale ? 0x6d8494 : 0x7af0ff })
      );
      marker.position.copy(proj.tip);
      group.add(marker);
      if (node.self || state.selectedId === id || node.shortName === "SITE") {
        var ring = new THREE.Mesh(
          new THREE.TorusGeometry(radius * 1.85, 1.25, 8, 28),
          makeGlowMaterial(node.self ? 0xf5b942 : 0xffffff, 0.92)
        );
        ring.position.copy(proj.tip);
        group.add(ring);
      }
      three.nodeGroup.add(group);
    });
  }
  function arcPoints(from, to, liftPx) {
    var a = state.nodes[from], b = state.nodes[to];
    if (!a || !b || a.lat == null || b.lat == null || !state.map) return null;
    var pts = [];
    for (var i = 0; i <= 32; i++) {
      var t = i / 32;
      var p = state.map.project([a.lon + (b.lon - a.lon) * t, a.lat + (b.lat - a.lat) * t]);
      pts.push(new THREE.Vector3(p.x, p.y - 12 - Math.sin(Math.PI * t) * liftPx, 0));
    }
    return pts;
  }
  function addArc(group, pts, color, opacity, dashed) {
    if (!pts || pts.length < 2) return;
    var geom = new THREE.BufferGeometry().setFromPoints(pts);
    var mat = dashed
      ? new THREE.LineDashedMaterial({ color: color, transparent: true, opacity: opacity, dashSize: 9, gapSize: 6 })
      : new THREE.LineBasicMaterial({ color: color, transparent: true, opacity: opacity });
    var line = new THREE.Line(geom, mat);
    if (dashed) line.computeLineDistances();
    group.add(line);
    group.add(new THREE.Line(geom.clone(), new THREE.LineBasicMaterial({ color: color, transparent: true, opacity: opacity * 0.28 })));
  }
  function rebuildLinks() {
    if (!three.linkGroup) return;
    clearGroup(three.linkGroup);
    if (!state.layers.showLinks) return;
    state.links.forEach(function (link) {
      var selected = state.selectedId && (link.from === state.selectedId || link.to === state.selectedId);
      addArc(three.linkGroup, arcPoints(link.from, link.to, 28), link.color || colorForSnr(link.snr), selected ? 0.9 : (state.selectedId ? 0.16 : 0.42), link.evidence !== "measured");
    });
  }
  function spawnPacket(packet) {
    if (!state.layers.showPackets && !packet.traceroute) return;
    var cap = state.qualityScale < 0.7 ? 28 : (window.innerWidth > 900 ? 64 : 40);
    if (state.packets.length > cap) state.packets.shift();
    var hops = packet.hops && packet.hops.length ? packet.hops : [];
    state.packets.push({ packet: packet, hops: hops, hopIndex: 0, t: 0, pulseOnly: !hops.length, started: performance.now() });
    var dest = hops.length ? hops[hops.length - 1].to : packet.origin;
    if (dest) state.pulses.push({ id: dest, started: performance.now() });
  }
  function rebuildPacketMeshes(now) {
    if (!three.packetGroup) return;
    clearGroup(three.packetGroup);
    var keep = [];
    state.packets.forEach(function (anim) {
      if (anim.pulseOnly) {
        if (now - anim.started < 1000) {
          keep.push(anim);
          var node = state.nodes[anim.packet.origin];
          if (node && node.lat != null) {
            var tip = projectNode(node, 0).tip;
            var pulse = new THREE.Mesh(new THREE.SphereGeometry(8 * (1 + (now - anim.started) / 1000), 12, 10), makeGlowMaterial(anim.packet.color || "#3ED6EA", 0.4));
            pulse.position.copy(tip);
            three.packetGroup.add(pulse);
          }
        }
        return;
      }
      var hop = anim.hops[anim.hopIndex];
      if (!hop) return;
      anim.t += 0.018 * state.qualityScale;
      if (anim.t >= 1) {
        anim.t = 0;
        anim.hopIndex += 1;
        hop = anim.hops[anim.hopIndex];
        if (!hop) {
          if (anim.hops.length) state.pulses.push({ id: anim.hops[anim.hops.length - 1].to, started: now });
          return;
        }
      }
      keep.push(anim);
      var pts = arcPoints(hop.from, hop.to, hop.isReturn ? 46 : 34);
      if (!pts) return;
      addArc(three.packetGroup, pts, hop.color || colorForSnr(hop.snr), 0.72, hop.evidence !== "measured");
      var idx = Math.min(pts.length - 1, Math.floor(anim.t * (pts.length - 1)));
      var bead = new THREE.Mesh(new THREE.SphereGeometry(6.2, 12, 10), new THREE.MeshBasicMaterial({ color: hop.color || "#3ED6EA" }));
      bead.position.copy(pts[idx]);
      three.packetGroup.add(bead);
      var halo = new THREE.Mesh(new THREE.SphereGeometry(11, 12, 10), makeGlowMaterial(hop.color || "#3ED6EA", 0.22));
      halo.position.copy(pts[idx]);
      three.packetGroup.add(halo);
      for (var i = Math.max(0, idx - 7); i < idx; i++) {
        var trail = new THREE.Mesh(new THREE.SphereGeometry(Math.max(1.5, 4.4 - (idx - i) * 0.4), 8, 6), makeGlowMaterial(hop.color || "#3ED6EA", 0.28));
        trail.position.copy(pts[i]);
        three.packetGroup.add(trail);
      }
    });
    state.packets = keep;
    state.pulses = state.pulses.filter(function (pulse) {
      if (now - pulse.started > 900) return false;
      var node = state.nodes[pulse.id];
      if (!node || node.lat == null) return false;
      var tip = projectNode(node, 0).tip;
      var ring = new THREE.Mesh(new THREE.TorusGeometry(10 + (now - pulse.started) / 40, 1.3, 8, 28), makeGlowMaterial(0x7af0ff, 0.55));
      ring.position.copy(tip);
      three.packetGroup.add(ring);
      return true;
    });
  }
  function updateLabels() {
    var root = document.getElementById("labels");
    if (!root || !state.map) return;
    root.innerHTML = "";
    if (!state.layers.showLabels) return;
    var zoom = state.map.getZoom();
    var font = Math.max(10, Math.min(15, 9 + (zoom - 9) * 1.15));
    var shown = 0;
    var maxLabels = window.innerWidth > 900 ? 32 : 16;
    Object.keys(state.nodes).sort(function (a, b) {
      var na = state.nodes[a], nb = state.nodes[b];
      return ((nb.self ? 8 : 0) + (nb.favorite ? 4 : 0) + (nb.infra ? 2 : 0)) - ((na.self ? 8 : 0) + (na.favorite ? 4 : 0) + (na.infra ? 2 : 0));
    }).forEach(function (id) {
      if (shown >= maxLabels) return;
      var node = state.nodes[id];
      if (node.lat == null) return;
      if (!node.self && !node.favorite && !node.infra && state.selectedId !== id && zoom < 10.6) return;
      var tip = projectNode(node, 0).tip;
      var el = document.createElement("div");
      el.className = "node-label" + (node.self ? " self" : "") + (node.favorite ? " favorite" : "") + (node.shortName === "SITE" ? " site" : "");
      el.style.left = tip.x + "px";
      el.style.top = tip.y + "px";
      el.style.fontSize = font + "px";
      var hex = String(id || "").replace(/^!/, "");
      if (node.longName && node.shortName && node.longName !== hex && node.shortName !== hex) {
        el.textContent = node.longName + " (" + node.shortName + ")";
        el.title = hex;
      } else {
        el.textContent = node.longName || node.shortName || hex;
      }
      root.appendChild(el);
      shown += 1;
    });
    if (state.traceroute && state.layers.showTraceroutes) {
      (state.traceroute.forward || []).concat(state.traceroute.returned || []).forEach(function (hop, idx) {
        var a = state.nodes[hop.from], b = state.nodes[hop.to];
        if (!a || !b || a.lat == null || b.lat == null) return;
        var mid = state.map.project([(a.lon + b.lon) / 2, (a.lat + b.lat) / 2]);
        var el = document.createElement("div");
        el.className = "hop-label";
        el.style.left = mid.x + "px";
        el.style.top = (mid.y - 18) + "px";
        var fromNode = state.nodes[hop.from] || {};
        var hopName = fromNode.longName || fromNode.shortName || String(hop.from || "").replace(/^!/, "");
        var hopShort = fromNode.shortName && fromNode.shortName !== hopName ? " (" + fromNode.shortName + ")" : "";
        var hopHex = String(hop.from || "").replace(/^!/, "");
        var snrText = hop.snr == null ? "" : " " + (Math.round(hop.snr * 10) / 10) + " dB";
        el.textContent = (hop.isReturn ? "R" : "F") + (idx + 1) + " " + hopName + hopShort;
        el.title = hopHex + snrText;
        root.appendChild(el);
      });
    }
  }
  function applyCamera(camera, animate) {
    if (!state.map || !camera) return;
    var opts = { center: [camera.lon, camera.lat], zoom: camera.zoom, bearing: camera.bearing, pitch: Math.max(0, Math.min(70, camera.pitch || 58)) };
    if (animate) state.map.flyTo(Object.assign({ duration: 1600, curve: 1.35, speed: 0.7 }, opts));
    else state.map.jumpTo(opts);
  }
  function fitNetwork() {
    var coords = [];
    Object.keys(state.nodes).forEach(function (id) {
      var n = state.nodes[id];
      if (n.lat != null) coords.push([n.lon, n.lat]);
    });
    if (!coords.length || !state.map) return;
    var bounds = coords.reduce(function (b, c) { return b.extend(c); }, new maplibregl.LngLatBounds(coords[0], coords[0]));
    state.map.fitBounds(bounds, { padding: 90, pitch: 58, duration: 1400, maxZoom: 11.6 });
  }
  function applyViewshed(vs) {
    state.viewshed = vs;
    if (!state.map || !vs || !vs.url) return;
    if (state.map.getLayer("viewshed")) state.map.removeLayer("viewshed");
    if (state.map.getSource("viewshed")) state.map.removeSource("viewshed");
    state.map.addSource("viewshed", {
      type: "image",
      url: vs.url,
      coordinates: [[vs.west, vs.north], [vs.east, vs.north], [vs.east, vs.south], [vs.west, vs.south]]
    });
    state.map.addLayer({
      id: "viewshed",
      type: "raster",
      source: "viewshed",
      paint: { "raster-opacity": state.showViewshed ? 0.48 : 0, "raster-fade-duration": 0 }
    });
  }
  function buildStyle() {
    return {
      version: 8,
      sources: {
        dem: { type: "raster-dem", tiles: [DEM_TILES], encoding: "terrarium", tileSize: 256, maxzoom: 15 },
        hillshade: { type: "raster-dem", tiles: [DEM_TILES], encoding: "terrarium", tileSize: 256, maxzoom: 15 },
        carto: { type: "raster", tiles: [CARTO_TILES], tileSize: 256, maxzoom: 16 }
      },
      layers: [
        { id: "bg", type: "background", paint: { "background-color": "#061018" } },
        { id: "carto", type: "raster", source: "carto", paint: { "raster-opacity": 0.96, "raster-saturation": -0.05 } },
        { id: "hillshade", type: "hillshade", source: "hillshade", paint: { "hillshade-exaggeration": 0.48, "hillshade-shadow-color": "#031018", "hillshade-highlight-color": "#b7e7f2", "hillshade-accent-color": "#123044", "hillshade-illumination-direction": 315 } }
      ],
      terrain: { source: "dem", exaggeration: state.layers.exaggeration || 1.65 }
    };
  }
  function resizeOverlay() {
    if (!three.renderer || !state.map) return;
    var canvas = state.map.getCanvas();
    var w = canvas.clientWidth || window.innerWidth;
    var h = canvas.clientHeight || window.innerHeight;
    var overlay = document.getElementById("overlay");
    if (overlay) { overlay.width = w; overlay.height = h; }
    three.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, state.qualityScale < 0.7 ? 1.15 : 1.6));
    three.renderer.setSize(w, h, false);
    three.camera.left = 0; three.camera.right = w; three.camera.top = 0; three.camera.bottom = h;
    three.camera.updateProjectionMatrix();
  }
  function applyQuality() {
    if (state.quality === "high") state.qualityScale = 1;
    else if (state.quality === "balanced") state.qualityScale = 0.8;
    else if (state.quality === "battery") state.qualityScale = 0.55;
    else state.qualityScale = state.fpsEma < 28 ? 0.55 : (state.fpsEma < 45 ? 0.8 : 1);
    if (state.map) {
      var pr = state.qualityScale < 0.7 ? 1.15 : (window.innerWidth > 900 ? 1.4 : 1.75);
      if (state.map.setPixelRatio && Math.abs((state.pixelRatio || 0) - pr) > 0.01) {
        state.pixelRatio = pr;
        state.map.setPixelRatio(pr);
      }
    }
  }
  function renderOverlay() {
    if (!three.ready || !state.map) return;
    if (state.paused) return;
    var now = performance.now();
    if (state.lastFrame) {
      var dt = now - state.lastFrame;
      if (dt > 0) state.fpsEma = state.fpsEma * 0.9 + (1000 / dt) * 0.1;
    }
    state.lastFrame = now;
    if (state.quality === "auto" && (!state.lastQualityAt || now - state.lastQualityAt > 1000)) {
      state.lastQualityAt = now;
      applyQuality();
    }
    if (state.dirty) {
      resizeOverlay();
      rebuildNodes();
      rebuildLinks();
      updateLabels();
      state.dirty = false;
    }
    if (!state.lastPacketAt || now - state.lastPacketAt > 32) {
      state.lastPacketAt = now;
      rebuildPacketMeshes(now);
    }
    three.renderer.render(three.scene, three.camera);
    if (state.orbit && (!state.lastOrbitAt || now - state.lastOrbitAt > 40)) {
      state.lastOrbitAt = now;
      state.map.setBearing(state.map.getBearing() + 0.12);
    }
    requestAnimationFrame(renderOverlay);
  }
  function addCustomLayer() {
    ensureThree();
    three.camera = new THREE.OrthographicCamera(0, window.innerWidth, 0, window.innerHeight, -100, 100);
    three.renderer = new THREE.WebGLRenderer({
      canvas: document.getElementById("overlay"),
      alpha: true,
      antialias: true,
      premultipliedAlpha: false
    });
    three.renderer.setClearColor(0x000000, 0);
    three.ready = true;
    resizeOverlay();
    renderOverlay();
  }
  function loadDemo() {
    var demoNodes = [
      ["!e41e0001", "HOME", 42.1292, -80.0851, true, true, false],
      ["!e41e0002", "HRBR", 42.1540, -80.0780, false, true, true],
      ["!e41e0003", "MILL", 42.1020, -80.1120, false, false, true],
      ["!e41e0004", "PRES", 42.1605, -80.0950, false, false, true],
      ["!e41e0005", "FRNT", 42.1368, -80.0859, false, false, true],
      ["!e41e0006", "EDIN", 41.8742, -80.1317, false, false, true],
      ["!e41e0007", "MCKN", 41.9960, -80.1470, false, false, true],
      ["!e41e0008", "HRBC", 42.1700, -79.9900, false, false, true],
      ["!e41e0009", "FAIR", 42.0310, -80.2550, false, false, true],
      ["!e41e000a", "GNON", 42.0003, -80.3181, false, false, false],
      ["!e41e000b", "WQLF", 41.9420, -79.9840, false, false, false],
      ["!e41e000c", "CRRY", 41.9200, -79.6400, false, false, true],
      ["!e41e000d", "NORT", 42.2156, -79.8340, false, false, true],
      ["!e41e000e", "UNIN", 41.8995, -79.8453, false, false, false],
      ["!e41e000f", "MOBL", 42.0900, -80.0500, false, false, false],
      ["!e41e0010", "SITE", 42.0780, -80.0200, false, true, false]
    ];
    demoNodes.forEach(function (row) {
      state.nodes[row[0]] = { id: row[0], shortName: row[1], longName: row[1], lat: row[2], lon: row[3], self: row[4], favorite: row[5], infra: row[6], antennaM: row[6] ? 12 : 3, stale: false };
    });
    state.links = [
      { from: "!e41e0001", to: "!e41e0002", snr: 8.5, evidence: "measured", color: "#2EE59A" },
      { from: "!e41e0002", to: "!e41e0001", snr: 7.2, evidence: "measured", color: "#2EE59A" },
      { from: "!e41e0001", to: "!e41e0003", snr: 4.0, evidence: "measured", color: "#F5B942" },
      { from: "!e41e0003", to: "!e41e0005", snr: 6.5, evidence: "measured", color: "#2EE59A" },
      { from: "!e41e0005", to: "!e41e0002", snr: 9.0, evidence: "measured", color: "#2EE59A" },
      { from: "!e41e0002", to: "!e41e0004", snr: 5.5, evidence: "measured", color: "#F5B942" },
      { from: "!e41e0004", to: "!e41e0008", snr: 3.2, evidence: "measured", color: "#FF8A3D" },
      { from: "!e41e0003", to: "!e41e0007", snr: 1.5, evidence: "measured", color: "#FF5A6E" },
      { from: "!e41e0007", to: "!e41e0006", snr: 6.0, evidence: "measured", color: "#2EE59A" },
      { from: "!e41e0008", to: "!e41e000d", snr: 8.8, evidence: "measured", color: "#2EE59A" },
      { from: "!e41e0001", to: "!e41e000f", snr: -2.0, evidence: "estimated", color: "#FF8A3D" },
      { from: "!e41e0005", to: "!e41e0010", snr: 6.8, evidence: "estimated", color: "#F5B942" }
    ];
    state.demo = true;
    state.dirty = true;
    setBrand(true, "Lake Effect Mesh · lemesh.us");
    setStatus("Demo · Lake Erie mesh");
    spawnPacket({ origin: "!e41e0002", color: "#2EE59A", hops: [{ from: "!e41e0002", to: "!e41e0001", snr: 8.5, evidence: "measured", color: "#2EE59A" }] });
    applyTraceroute({
      forward: [
        { from: "!e41e0001", to: "!e41e0003", snr: 4.0, evidence: "measured", color: "#F5B942" },
        { from: "!e41e0003", to: "!e41e0007", snr: 1.5, evidence: "measured", color: "#FF5A6E" },
        { from: "!e41e0007", to: "!e41e0006", snr: 6.0, evidence: "measured", color: "#2EE59A" }
      ],
      returned: [
        { from: "!e41e0006", to: "!e41e0007", snr: 5.2, evidence: "measured", color: "#F5B942", isReturn: true },
        { from: "!e41e0007", to: "!e41e0005", snr: 3.0, evidence: "measured", color: "#FF8A3D", isReturn: true },
        { from: "!e41e0005", to: "!e41e0001", snr: 7.5, evidence: "measured", color: "#2EE59A", isReturn: true }
      ]
    });
  }
  function applyNodes(list) {
    state.nodes = {};
    (list || []).forEach(function (n) { state.nodes[n.id] = n; });
    state.dirty = true;
  }
  function applyTraceroute(tr) {
    state.traceroute = tr;
    if (!tr) return;
    spawnPacket({ origin: tr.requester, traceroute: true, hops: (tr.forward || []).concat(tr.returned || []).concat(tr.estimatedReturn || []), color: "#3ED6EA" });
    if (tr.diagnosis && tr.diagnosis.summary) setStatus(tr.diagnosis.summary);
  }
  function onHostMessage(raw) {
    var msg = typeof raw === "string" ? JSON.parse(raw) : raw;
    if (!msg || !msg.type) return;
    if (msg.type === "init") {
      state.demo = !!msg.demo;
      state.presentation = !!msg.presentation;
      document.body.classList.toggle("presentation", state.presentation);
      if (typeof msg.branding === "boolean") setBrand(msg.branding, msg.brandText || "Lake Effect Mesh · lemesh.us");
      if (msg.quality) { state.quality = msg.quality; applyQuality(); }
      if (msg.layers) state.layers = Object.assign(state.layers, msg.layers);
      if (msg.camera) state.camera = msg.camera;
      if (msg.nodes) applyNodes(msg.nodes);
      if (msg.links) state.links = msg.links;
      if (msg.viewshed) applyViewshed(msg.viewshed);
      if (state.map) {
        applyCamera(state.camera, false);
        try { state.map.setTerrain({ source: "dem", exaggeration: state.layers.exaggeration }); } catch (e) {}
      }
      if (state.demo && (!msg.nodes || !msg.nodes.length)) loadDemo();
      if (state.presentation) state.orbit = true;
      setStatus(msg.demo ? "Demo · synthetic" : ((msg.nodes || []).length + " nodes · live topology"));
    } else if (msg.type === "nodes.delta") {
      applyNodes(msg.nodes);
    } else if (msg.type === "links.delta") {
      state.links = msg.links || [];
      state.dirty = true;
    } else if (msg.type === "packets") {
      (msg.packets || []).forEach(spawnPacket);
    } else if (msg.type === "traceroute") {
      applyTraceroute(msg);
    } else if (msg.type === "viewshed") {
      applyViewshed(msg);
    } else if (msg.type === "view.set") {
      if (msg.layers) {
        state.layers = Object.assign(state.layers, msg.layers);
        if (state.map && msg.layers.exaggeration) state.map.setTerrain({ source: "dem", exaggeration: state.layers.exaggeration });
      }
      if (msg.camera) applyCamera(msg.camera, true);
      if (typeof msg.presentation === "boolean") {
        state.presentation = msg.presentation;
        document.body.classList.toggle("presentation", state.presentation);
        state.orbit = state.presentation;
      }
      if (typeof msg.branding === "boolean") setBrand(msg.branding, msg.brandText);
      if (msg.quality) { state.quality = msg.quality; applyQuality(); }
      if (typeof msg.showViewshed === "boolean") {
        state.showViewshed = msg.showViewshed;
        if (state.map && state.map.getLayer("viewshed")) state.map.setPaintProperty("viewshed", "raster-opacity", state.showViewshed ? 0.48 : 0);
      }
      if (msg.command === "fit") fitNetwork();
      if (msg.command === "north") state.map && state.map.flyTo({ bearing: 0, duration: 700 });
      if (msg.command === "tilt") state.map && state.map.flyTo({ pitch: Math.min(70, (state.map.getPitch() + 10)), duration: 600 });
      if (msg.command === "rotate") state.map && state.map.flyTo({ bearing: state.map.getBearing() + 28, duration: 700 });
      if (msg.command === "orbit") state.orbit = !state.orbit;
      if (msg.command === "self") {
        var self = Object.keys(state.nodes).map(function (id) { return state.nodes[id]; }).filter(function (n) { return n.self; })[0];
        if (self && state.map) state.map.flyTo({ center: [self.lon, self.lat], zoom: 12.1, pitch: 58, duration: 1400 });
      }
      if (msg.command === "site") {
        var site = state.nodes["!e41e0010"] || Object.keys(state.nodes).map(function (id) { return state.nodes[id]; }).filter(function (n) { return n.shortName === "SITE"; })[0];
        if (site && state.map) state.map.flyTo({ center: [site.lon, site.lat], zoom: 11.6, pitch: 60, duration: 1800 });
      }
    } else if (msg.type === "capture") {
      try { post({ type: "capture", dataUrl: state.map.getCanvas().toDataURL("image/png") }); }
      catch (e) { post({ type: "capture", dataUrl: "" }); }
    }
  }
  function startMap() {
    if (typeof maplibregl === "undefined" || typeof THREE === "undefined") {
      setStatus("Renderer libraries failed to load");
      return;
    }
    applyQuality();
    state.map = new maplibregl.Map({
      container: "map",
      style: buildStyle(),
      center: [state.camera.lon, state.camera.lat],
      zoom: state.camera.zoom,
      pitch: state.camera.pitch,
      bearing: state.camera.bearing,
      maxPitch: 70,
      attributionControl: true
    });
    state.map.addControl(new maplibregl.NavigationControl({ visualizePitch: true }), "top-right");
    state.map.touchPitch.enable();
    state.map.dragRotate.enable();
    var booted = false;
    function bootScene() {
      if (booted) return;
      booted = true;
      addCustomLayer();
      if (STANDALONE) {
        document.body.classList.add("presentation");
        loadDemo();
        setTimeout(function () {
          state.map.flyTo({ center: [-80.07, 42.10], zoom: 10.35, pitch: 60, bearing: -28, duration: 2200 });
        }, 400);
      }
      post({ type: "ready" });
    }
    state.map.on("load", function () { setStatus("Terrain style loaded"); });
    state.map.on("idle", function () {
      if (state.map.isSourceLoaded && state.map.isSourceLoaded("carto")) bootScene();
    });
    state.map.on("error", function (e) {
      var message = e && e.error && e.error.message ? e.error.message : "Map error";
      setStatus(message);
    });
    setTimeout(function () {
      if (state.map.isSourceLoaded && state.map.isSourceLoaded("carto")) bootScene();
    }, 12000);
    setTimeout(bootScene, 60000);
    state.map.on("move", function () { state.dirty = true; });
    state.map.on("resize", function () { state.dirty = true; });
    state.map.on("moveend", function () {
      state.dirty = true;
      var c = state.map.getCenter();
      post({ type: "camera", lat: c.lat, lon: c.lng, zoom: state.map.getZoom(), bearing: state.map.getBearing(), pitch: state.map.getPitch() });
    });
    state.map.on("click", function (e) {
      state.orbit = false;
      var best = null, bestD = 28;
      Object.keys(state.nodes).forEach(function (id) {
        var n = state.nodes[id];
        if (n.lat == null) return;
        var p = state.map.project([n.lon, n.lat]);
        var d = Math.hypot(p.x - e.point.x, p.y - e.point.y);
        if (d < bestD) { bestD = d; best = id; }
      });
      if (best) { state.selectedId = best; post({ type: "nodeTap", id: best }); }
    });
  }
    window.TopologyApp = {
    onHostMessage: onHostMessage,
    setPaused: function (paused) {
      state.paused = !!paused;
      if (!state.paused && three.ready) {
        state.dirty = true;
        requestAnimationFrame(renderOverlay);
      }
    },
    fitNetwork: fitNetwork,
    getState: function () { return state; }
  };
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", startMap);
  else startMap();
  setInterval(function () {
    if (state.demo && !state.paused && state.map) {
      var ids = Object.keys(state.nodes);
      if (ids.length > 2) {
        var a = ids[Math.floor(Math.random() * ids.length)];
        var b = ids[Math.floor(Math.random() * ids.length)];
        if (a !== b) {
          var snr = (Math.random() * 12) - 2;
          spawnPacket({ origin: a, hops: [{ from: a, to: b, snr: snr, evidence: Math.random() > 0.7 ? "estimated" : "measured", color: colorForSnr(snr) }] });
        }
      }
    }
  }, 1100);
})();
