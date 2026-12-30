(function () {
  "use strict";

  var STANDALONE = location.protocol === "file:" || location.hostname === "localhost" || location.hostname === "127.0.0.1";
  var ASSET_ORIGIN = STANDALONE ? "" : "https://appassets.androidplatform.net";
  var DEM_TILES = STANDALONE
    ? "/tiles/dem/{z}/{x}/{y}.png"
    : ASSET_ORIGIN + "/tiles/dem/{z}/{x}/{y}.png";
  var CARTO_TILES = STANDALONE
    ? "/tiles/carto/{z}/{x}/{y}.png"
    : ASSET_ORIGIN + "/tiles/carto/{z}/{x}/{y}.png";

  var state = {
    map: null,
    nodes: {},
    links: [],
    packets: [],
    traceroute: null,
    layers: { showLinks: true, showPackets: true, showTraceroutes: true, showLabels: true, exaggeration: 1.5, privacy: false },
    camera: { lat: 42.1292, lon: -80.0851, zoom: 10.4, bearing: -18, pitch: 54 },
    paused: false,
    demo: STANDALONE,
    presentation: false,
    cartoEnabled: !STANDALONE,
    selectedId: null,
    quality: 1,
    lastFrame: 0,
    fpsEma: 60,
    orbit: false
  };

  var three = {
    renderer: null,
    scene: null,
    camera: null,
    nodeGroup: null,
    linkGroup: null,
    packetGroup: null,
    ready: false
  };

  function post(msg) {
    var payload = JSON.stringify(msg);
    try {
      if (window.TopologyHost && window.TopologyHost.postMessage) {
        window.TopologyHost.postMessage(payload);
      }
    } catch (e) {}
  }

  function setStatus(text) {
    var el = document.getElementById("status");
    if (el) el.textContent = text;
  }

  function hexToRgb(hex) {
    var h = (hex || "#3ED6EA").replace("#", "");
    return {
      r: parseInt(h.slice(0, 2), 16) / 255,
      g: parseInt(h.slice(2, 4), 16) / 255,
      b: parseInt(h.slice(4, 6), 16) / 255
    };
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
    return (ground + (node.antennaM || 8)) * (state.layers.exaggeration || 1.5);
  }

  function mercator(lon, lat, alt) {
    return maplibregl.MercatorCoordinate.fromLngLat([lon, lat], alt);
  }

  function makeGlowMaterial(color, opacity) {
    return new THREE.MeshBasicMaterial({
      color: color,
      transparent: true,
      opacity: opacity,
      depthWrite: false
    });
  }

  function ensureThree() {
    if (three.scene) return;
    three.camera = new THREE.Camera();
    three.scene = new THREE.Scene();
    three.nodeGroup = new THREE.Group();
    three.linkGroup = new THREE.Group();
    three.packetGroup = new THREE.Group();
    three.scene.add(three.linkGroup);
    three.scene.add(three.nodeGroup);
    three.scene.add(three.packetGroup);
    var ambient = new THREE.AmbientLight(0x9ad7e6, 0.85);
    var dir = new THREE.DirectionalLight(0xffffff, 0.55);
    dir.position.set(0.4, 0.8, 0.3);
    three.scene.add(ambient);
    three.scene.add(dir);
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
    var elevBoost = Math.min(28, Math.max(8, ((node.antennaM || 8) * (state.layers.exaggeration || 1.5)) * 0.35));
    return new THREE.Vector3(p.x, p.y - elevBoost - (liftPx || 0), 0);
  }

  function rebuildNodes() {
    if (!three.nodeGroup || !state.map) return;
    clearGroup(three.nodeGroup);
    Object.keys(state.nodes).forEach(function (id) {
      var node = state.nodes[id];
      if (node.lat == null || node.lon == null) return;
      var tip = projectNode(node, node.infra ? 18 : 12);
      var base = state.map.project([node.lon, node.lat]);
      var group = new THREE.Group();
      group.userData.id = id;

      var stem = new THREE.Mesh(
        new THREE.CylinderGeometry(1.4, 1.4, Math.max(8, base.y - tip.y), 8),
        makeGlowMaterial(node.self ? 0xf5b942 : node.infra ? 0x3ed6ea : 0x8fd3e0, node.stale ? 0.28 : 0.75)
      );
      stem.position.set(base.x, (base.y + tip.y) / 2, 0);
      group.add(stem);

      var radius = node.self ? 8 : node.infra ? 6.5 : 5;
      var marker = new THREE.Mesh(
        node.infra ? new THREE.OctahedronGeometry(radius, 0) : new THREE.SphereGeometry(radius, 12, 10),
        new THREE.MeshBasicMaterial({
          color: node.self ? 0xf5b942 : node.favorite ? 0xb48cff : node.stale ? 0x6d8494 : 0x3ed6ea
        })
      );
      marker.position.copy(tip);
      group.add(marker);

      if (node.self || state.selectedId === id) {
        var ring = new THREE.Mesh(
          new THREE.TorusGeometry(radius * 1.7, 1.1, 8, 24),
          makeGlowMaterial(node.self ? 0xf5b942 : 0x3ed6ea, 0.9)
        );
        ring.position.copy(tip);
        group.add(ring);
      }
      three.nodeGroup.add(group);
    });
  }

  function arcPoints(from, to, liftMeters) {
    var a = state.nodes[from];
    var b = state.nodes[to];
    if (!a || !b || a.lat == null || b.lat == null || !state.map) return null;
    var pts = [];
    var steps = 28;
    var liftPx = Math.max(18, Math.min(70, liftMeters / 8));
    for (var i = 0; i <= steps; i++) {
      var t = i / steps;
      var lon = a.lon + (b.lon - a.lon) * t;
      var lat = a.lat + (b.lat - a.lat) * t;
      var p = state.map.project([lon, lat]);
      var arch = Math.sin(Math.PI * t) * liftPx;
      pts.push(new THREE.Vector3(p.x, p.y - 10 - arch, 0));
    }
    return pts;
  }

  function addArc(group, pts, color, opacity, dashed) {
    if (!pts || pts.length < 2) return;
    var geom = new THREE.BufferGeometry().setFromPoints(pts);
    var mat = dashed
      ? new THREE.LineDashedMaterial({ color: color, transparent: true, opacity: opacity, dashSize: 8, gapSize: 6 })
      : new THREE.LineBasicMaterial({ color: color, transparent: true, opacity: opacity });
    var line = new THREE.Line(geom, mat);
    if (dashed) line.computeLineDistances();
    group.add(line);
    var halo = new THREE.Line(
      geom.clone(),
      new THREE.LineBasicMaterial({ color: color, transparent: true, opacity: opacity * 0.28 })
    );
    group.add(halo);
  }

  function rebuildLinks() {
    if (!three.linkGroup) return;
    clearGroup(three.linkGroup);
    if (!state.layers.showLinks) return;
    state.links.forEach(function (link) {
      var selected = state.selectedId && (link.from === state.selectedId || link.to === state.selectedId);
      var opacity = selected ? 0.85 : (state.selectedId ? 0.18 : 0.38);
      var pts = arcPoints(link.from, link.to, 180);
      addArc(three.linkGroup, pts, link.color || colorForSnr(link.snr), opacity, link.evidence !== "measured");
    });
  }

  function spawnPacket(packet) {
    if (!state.layers.showPackets && !packet.traceroute) return;
    if (state.packets.length > (window.innerWidth > 900 ? 72 : 40)) state.packets.shift();
    var hops = packet.hops && packet.hops.length ? packet.hops : [];
    if (!hops.length && packet.origin && state.nodes[packet.origin]) {
      state.packets.push({
        packet: packet,
        hops: [],
        hopIndex: 0,
        t: 0,
        pulseOnly: true,
        started: performance.now()
      });
      return;
    }
    state.packets.push({
      packet: packet,
      hops: hops,
      hopIndex: 0,
      t: 0,
      pulseOnly: false,
      started: performance.now()
    });
  }

  function rebuildPacketMeshes(now) {
    if (!three.packetGroup) return;
    clearGroup(three.packetGroup);
    var keep = [];
    state.packets.forEach(function (anim) {
      var hopDur = 720;
      if (anim.pulseOnly) {
        if (now - anim.started < 900) {
          keep.push(anim);
          var node = state.nodes[anim.packet.origin];
          if (node && node.lat != null) {
            var tip = projectNode(node, 12);
            var pulse = new THREE.Mesh(
              new THREE.SphereGeometry(7 * (1 + ((now - anim.started) / 900)), 10, 8),
              makeGlowMaterial(anim.packet.color || "#3ED6EA", 0.45)
            );
            pulse.position.copy(tip);
            three.packetGroup.add(pulse);
          }
        }
        return;
      }
      var hop = anim.hops[anim.hopIndex];
      if (!hop) return;
      anim.t += 16 / hopDur;
      if (anim.t >= 1) {
        anim.t = 0;
        anim.hopIndex += 1;
        hop = anim.hops[anim.hopIndex];
        if (!hop) return;
      }
      keep.push(anim);
      var pts = arcPoints(hop.from, hop.to, hop.isReturn ? 320 : 240);
      if (!pts) return;
      addArc(three.packetGroup, pts, hop.color || colorForSnr(hop.snr), 0.55, hop.evidence !== "measured");
      var idx = Math.min(pts.length - 1, Math.floor(anim.t * (pts.length - 1)));
      var head = pts[idx];
      var bead = new THREE.Mesh(
        new THREE.SphereGeometry(5.5, 10, 8),
        new THREE.MeshBasicMaterial({ color: hop.color || "#3ED6EA" })
      );
      bead.position.copy(head);
      three.packetGroup.add(bead);
      var tailStart = Math.max(0, idx - 5);
      for (var i = tailStart; i < idx; i++) {
        var trail = new THREE.Mesh(
          new THREE.SphereGeometry(Math.max(1.4, 4.2 - (idx - i) * 0.45), 8, 6),
          makeGlowMaterial(hop.color || "#3ED6EA", 0.25)
        );
        trail.position.copy(pts[i]);
        three.packetGroup.add(trail);
      }
    });
    state.packets = keep;
  }

  function updateLabels() {
    var root = document.getElementById("labels");
    if (!root || !state.map) return;
    root.innerHTML = "";
    if (!state.layers.showLabels) return;
    var shown = 0;
    var maxLabels = window.innerWidth > 900 ? 28 : 14;
    var ids = Object.keys(state.nodes).sort(function (a, b) {
      var na = state.nodes[a], nb = state.nodes[b];
      var sa = (na.self ? 8 : 0) + (na.favorite ? 4 : 0) + (na.infra ? 2 : 0) + (state.selectedId === a ? 6 : 0);
      var sb = (nb.self ? 8 : 0) + (nb.favorite ? 4 : 0) + (nb.infra ? 2 : 0) + (state.selectedId === b ? 6 : 0);
      return sb - sa;
    });
    ids.forEach(function (id) {
      if (shown >= maxLabels) return;
      var node = state.nodes[id];
      if (node.lat == null) return;
      if (!node.self && !node.favorite && !node.infra && state.selectedId !== id && state.map.getZoom() < 11.2) return;
      var p = state.map.project([node.lon, node.lat]);
      var el = document.createElement("div");
      el.className = "node-label" + (node.self ? " self" : "") + (node.favorite ? " favorite" : "");
      el.style.left = p.x + "px";
      el.style.top = p.y + "px";
      el.textContent = node.shortName || node.longName || id;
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
        el.style.top = mid.y + "px";
        var snr = hop.snr == null ? "?" : (Math.round(hop.snr * 10) / 10) + " dB";
        el.textContent = (hop.isReturn ? "R" : "F") + (idx + 1) + " " + snr;
        root.appendChild(el);
      });
    }
  }

  function applyCamera(camera, animate) {
    if (!state.map || !camera) return;
    var opts = {
      center: [camera.lon, camera.lat],
      zoom: camera.zoom,
      bearing: camera.bearing,
      pitch: Math.max(0, Math.min(70, camera.pitch || 54))
    };
    if (animate) state.map.easeTo(Object.assign({ duration: 900 }, opts));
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
    state.map.fitBounds(bounds, { padding: 80, pitch: 54, duration: 900, maxZoom: 12.2 });
  }

  function buildStyle() {
    var sources = {
      dem: {
        type: "raster-dem",
        tiles: [DEM_TILES],
        encoding: "terrarium",
        tileSize: 256,
        maxzoom: 15
      }
    };
    var layers = [
      { id: "bg", type: "background", paint: { "background-color": "#061018" } }
    ];
    if (state.cartoEnabled && CARTO_TILES) {
      sources.carto = { type: "raster", tiles: [CARTO_TILES], tileSize: 256, maxzoom: 18 };
      layers.push({
        id: "carto",
        type: "raster",
        source: "carto",
        paint: { "raster-opacity": 0.78, "raster-saturation": -0.25, "raster-contrast": 0.08 }
      });
    }
    sources.hillshade = {
      type: "raster-dem",
      tiles: [DEM_TILES],
      encoding: "terrarium",
      tileSize: 256,
      maxzoom: 15
    };
    layers.push({
      id: "hillshade",
      type: "hillshade",
      source: "hillshade",
      paint: {
        "hillshade-exaggeration": 0.72,
        "hillshade-shadow-color": "#041018",
        "hillshade-highlight-color": "#9ad7e6",
        "hillshade-accent-color": "#123044"
      }
    });
    return {
      version: 8,
      sources: sources,
      layers: layers,
      terrain: { source: "dem", exaggeration: state.layers.exaggeration || 1.5 },
      sky: {
        "sky-color": "#061018",
        "horizon-color": "#123044",
        "fog-color": "#0a1c28",
        "sky-horizon-blend": 0.6,
        "horizon-fog-blend": 0.7,
        "fog-ground-blend": 0.4
      }
    };
  }

  function resizeOverlay() {
    if (!three.renderer || !state.map) return;
    var canvas = state.map.getCanvas();
    var w = canvas.clientWidth || window.innerWidth;
    var h = canvas.clientHeight || window.innerHeight;
    var overlay = document.getElementById("overlay");
    if (overlay) {
      overlay.width = w;
      overlay.height = h;
    }
    three.renderer.setSize(w, h, false);
    three.camera.left = 0;
    three.camera.right = w;
    three.camera.top = 0;
    three.camera.bottom = h;
    three.camera.updateProjectionMatrix();
  }

  function renderOverlay() {
    if (!three.ready || state.paused || !state.map) return;
    var now = performance.now();
    if (state.lastFrame) {
      var dt = now - state.lastFrame;
      if (dt > 0) state.fpsEma = state.fpsEma * 0.9 + (1000 / dt) * 0.1;
    }
    state.lastFrame = now;
    resizeOverlay();
    rebuildNodes();
    rebuildLinks();
    rebuildPacketMeshes(now);
    three.renderer.render(three.scene, three.camera);
    updateLabels();
    if (state.fpsEma < 28 && state.quality > 0.55) {
      state.quality = 0.55;
      setStatus("Performance mode · " + Math.round(state.fpsEma) + " fps");
    }
    requestAnimationFrame(renderOverlay);
  }

  function addCustomLayer() {
    ensureThree();
    var canvas = document.getElementById("overlay");
    three.camera = new THREE.OrthographicCamera(0, window.innerWidth, 0, window.innerHeight, -100, 100);
    three.renderer = new THREE.WebGLRenderer({
      canvas: canvas,
      alpha: true,
      antialias: state.quality > 0.7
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
      state.nodes[row[0]] = {
        id: row[0], shortName: row[1], longName: row[1], lat: row[2], lon: row[3],
        self: row[4], favorite: row[5], infra: row[6], antennaM: row[6] ? 12 : 3, stale: false
      };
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
    setStatus("Demo traffic · synthetic Erie mesh");
    rebuildNodes();
    rebuildLinks();
    spawnPacket({
      origin: "!e41e0002",
      color: "#2EE59A",
      hops: [{ from: "!e41e0002", to: "!e41e0001", snr: 8.5, evidence: "measured", color: "#2EE59A" }]
    });
    spawnPacket({
      origin: "!e41e0006",
      color: "#FF5A6E",
      hops: [
        { from: "!e41e0006", to: "!e41e0007", snr: 6.0, evidence: "measured", color: "#2EE59A" },
        { from: "!e41e0007", to: "!e41e0003", snr: 1.5, evidence: "estimated", color: "#FF5A6E" },
        { from: "!e41e0003", to: "!e41e0001", snr: 4.0, evidence: "measured", color: "#F5B942" }
      ]
    });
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
    rebuildNodes();
  }

  function applyTraceroute(tr) {
    state.traceroute = tr;
    if (!tr) return;
    var hops = (tr.forward || []).concat(tr.returned || []).concat(tr.estimatedReturn || []);
    spawnPacket({ origin: tr.requester, traceroute: true, hops: hops, color: "#3ED6EA" });
    if (tr.diagnosis && tr.diagnosis.summary) setStatus(tr.diagnosis.summary);
  }

  function onHostMessage(raw) {
    var msg = typeof raw === "string" ? JSON.parse(raw) : raw;
    if (!msg || !msg.type) return;
    if (msg.type === "init") {
      state.cartoEnabled = !!msg.cartoEnabled;
      state.demo = !!msg.demo;
      state.presentation = !!msg.presentation;
      document.body.classList.toggle("presentation", state.presentation);
      if (msg.layers) state.layers = Object.assign(state.layers, msg.layers);
      if (msg.camera) state.camera = msg.camera;
      if (msg.nodes) applyNodes(msg.nodes);
      if (msg.links) { state.links = msg.links; rebuildLinks(); }
      if (state.map) {
        applyCamera(state.camera, false);
        if (state.map.getTerrain()) state.map.setTerrain({ source: "dem", exaggeration: state.layers.exaggeration });
      }
      rebuildLinks();
      if (state.demo && (!msg.nodes || !msg.nodes.length)) loadDemo();
      setStatus(msg.demo ? "Demo traffic · synthetic" : ((msg.nodes || []).length + " nodes · live topology"));
    } else if (msg.type === "nodes.delta") {
      applyNodes(msg.nodes);
      setStatus((msg.nodes || []).length + " nodes" + (msg.unmappedCount ? " · " + msg.unmappedCount + " unmapped" : ""));
    } else if (msg.type === "links.delta") {
      state.links = msg.links || [];
      rebuildLinks();
    } else if (msg.type === "packets") {
      (msg.packets || []).forEach(spawnPacket);
      if (state.map) state.map.triggerRepaint();
    } else if (msg.type === "traceroute") {
      applyTraceroute(msg);
    } else if (msg.type === "view.set") {
      if (msg.layers) {
        state.layers = Object.assign(state.layers, msg.layers);
        if (state.map && msg.layers.exaggeration) {
          state.map.setTerrain({ source: "dem", exaggeration: state.layers.exaggeration });
        }
        rebuildNodes();
        rebuildLinks();
      }
      if (msg.camera) applyCamera(msg.camera, true);
      if (typeof msg.presentation === "boolean") {
        state.presentation = msg.presentation;
        document.body.classList.toggle("presentation", state.presentation);
      }
      if (msg.command === "fit") fitNetwork();
      if (msg.command === "north") state.map && state.map.easeTo({ bearing: 0, duration: 500 });
      if (msg.command === "tilt") state.map && state.map.easeTo({ pitch: Math.min(70, (state.map.getPitch() + 12) % 72), duration: 400 });
      if (msg.command === "rotate") state.map && state.map.easeTo({ bearing: state.map.getBearing() + 25, duration: 400 });
      if (msg.command === "orbit") state.orbit = !state.orbit;
      if (msg.command === "self") {
        var self = Object.keys(state.nodes).map(function (id) { return state.nodes[id]; }).filter(function (n) { return n.self; })[0];
        if (self && state.map) state.map.easeTo({ center: [self.lon, self.lat], zoom: 12, pitch: 56, duration: 800 });
      }
    } else if (msg.type === "capture") {
      try {
        var canvas = state.map.getCanvas();
        post({ type: "capture", dataUrl: canvas.toDataURL("image/png") });
      } catch (e) {
        post({ type: "capture", dataUrl: "" });
      }
    }
  }

  function startMap() {
    if (typeof maplibregl === "undefined" || typeof THREE === "undefined") {
      setStatus("Renderer libraries failed to load");
      return;
    }
    var pixelRatio = Math.min(window.devicePixelRatio || 1, window.innerWidth > 900 ? 1.5 : 2);
    state.map = new maplibregl.Map({
      container: "map",
      style: buildStyle(),
      center: [state.camera.lon, state.camera.lat],
      zoom: state.camera.zoom,
      pitch: state.camera.pitch,
      bearing: state.camera.bearing,
      maxPitch: 70,
      attributionControl: true,
      antialias: true,
      pixelRatio: pixelRatio,
      canvasContextAttributes: { antialias: true }
    });
    state.map.addControl(new maplibregl.NavigationControl({ visualizePitch: true }), "top-right");
    state.map.touchPitch.enable();
    state.map.dragRotate.enable();
    var booted = false;
    function bootScene() {
      if (booted) return;
      booted = true;
      try { addCustomLayer(); } catch (e) { setStatus("3D overlay failed"); }
      try { state.map.triggerRepaint(); } catch (e) {}
      setStatus(STANDALONE ? "Demo · Lake Erie terrain" : "Terrain ready");
      if (STANDALONE) loadDemo();
      post({ type: "ready" });
      fitNetwork();
    }
    state.map.on("load", bootScene);
    state.map.on("idle", bootScene);
    setTimeout(bootScene, 1800);
    state.map.on("moveend", function () {
      var c = state.map.getCenter();
      post({
        type: "camera",
        lat: c.lat,
        lon: c.lng,
        zoom: state.map.getZoom(),
        bearing: state.map.getBearing(),
        pitch: state.map.getPitch()
      });
      rebuildNodes();
      updateLabels();
    });
    state.map.on("click", function (e) {
      var best = null;
      var bestD = 28;
      Object.keys(state.nodes).forEach(function (id) {
        var n = state.nodes[id];
        if (n.lat == null) return;
        var p = state.map.project([n.lon, n.lat]);
        var d = Math.hypot(p.x - e.point.x, p.y - e.point.y);
        if (d < bestD) { bestD = d; best = id; }
      });
      if (best) {
        state.selectedId = best;
        rebuildNodes();
        rebuildLinks();
        post({ type: "nodeTap", id: best });
      }
    });
    state.map.on("error", function () {});
  }

  window.TopologyApp = {
    onHostMessage: onHostMessage,
    setPaused: function (paused) {
      state.paused = !!paused;
      if (!paused && state.map) state.map.triggerRepaint();
    },
    fitNetwork: fitNetwork,
    getState: function () { return state; }
  };

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", startMap);
  else startMap();

  setInterval(function () {
    if (state.orbit && state.map && !state.paused) {
      state.map.setBearing(state.map.getBearing() + 0.35);
      state.map.triggerRepaint();
    }
    if (state.demo && !state.paused && state.map) {
      if (Math.random() < 0.35) {
        var ids = Object.keys(state.nodes);
        if (ids.length > 2) {
          var a = ids[Math.floor(Math.random() * ids.length)];
          var b = ids[Math.floor(Math.random() * ids.length)];
          if (a !== b) {
            spawnPacket({
              origin: a,
              hops: [{ from: a, to: b, snr: (Math.random() * 12) - 2, evidence: Math.random() > 0.7 ? "estimated" : "measured", color: colorForSnr((Math.random() * 12) - 2) }]
            });
            state.map.triggerRepaint();
          }
        }
      }
    }
  }, 900);
})();
