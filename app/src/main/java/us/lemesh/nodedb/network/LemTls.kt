package us.lemesh.nodedb.network

import android.content.Context
import us.lemesh.nodedb.R
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * TLS for the Lake Effect Mesh broker. Validates against DigiCert Global Root G2
 * plus the platform trust store. Hostname verification stays enabled.
 */
object LemTls {
    fun sslSocketFactory(context: Context): SSLSocketFactory = sslContext(context).socketFactory

    fun trustManager(context: Context): X509TrustManager {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(trustStore(context))
        return tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    fun sslContext(context: Context): SSLContext {
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(trustManager(context)), null)
        return ctx
    }

    fun trustStore(context: Context): KeyStore {
        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        val bundled = loadBundledRoot(context)
        ks.setCertificateEntry("digicert-global-root-g2", bundled)
        val system = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        system.init(null as KeyStore?)
        system.trustManagers.filterIsInstance<X509TrustManager>().forEach { tm ->
            tm.acceptedIssuers.forEachIndexed { idx, cert ->
                ks.setCertificateEntry("system-$idx", cert)
            }
        }
        return ks
    }

    fun loadBundledRoot(context: Context): X509Certificate {
        context.resources.openRawResource(R.raw.digicert_global_root_g2).use { input ->
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(input) as X509Certificate
            val dn = cert.subjectX500Principal.name
            require(dn.contains("DigiCert Global Root G2")) {
                "Bundled CA is not DigiCert Global Root G2"
            }
            return cert
        }
    }
}
