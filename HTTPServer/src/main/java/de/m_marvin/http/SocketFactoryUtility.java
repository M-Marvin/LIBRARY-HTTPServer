package de.m_marvin.http;

import java.io.File;
import java.io.IOException;
import java.security.KeyManagementException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.UnrecoverableKeyException;
import java.security.cert.CertificateException;

import javax.net.ServerSocketFactory;
import javax.net.SocketFactory;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

public class SocketFactoryUtility {
	
	private SocketFactoryUtility() {}
	
	public static ServerSocketFactory createStandardServerFactory() {
		return ServerSocketFactory.getDefault();
	}
	
	public static SocketFactory createStandardFactory() {
		return SocketFactory.getDefault();
	}
	

	public static SSLServerSocketFactory createSecureTLSServerFactory(KeyManager[] keyManagers) throws KeyManagementException, NoSuchAlgorithmException {
		return createSecureTLSServerFactory(keyManagers, null);
	}
	
	public static SSLServerSocketFactory createSecureTLSServerFactory(KeyManager[] keyManagers, TrustManager[] trustManagers) throws KeyManagementException, NoSuchAlgorithmException {
		SSLContext sslContext = SSLContext.getInstance("TLS");
		sslContext.init(keyManagers, trustManagers, null);
		return sslContext.getServerSocketFactory();
	}

	public static SSLSocketFactory createSecureTLSFactory(TrustManager[] trustManagers) throws NoSuchAlgorithmException, KeyManagementException {
		return createSecureTLSFactory(null, trustManagers);
	}
	
	public static SSLSocketFactory createSecureTLSFactory(KeyManager[] keyManagers, TrustManager[] trustManagers) throws NoSuchAlgorithmException, KeyManagementException {
		SSLContext sslContext = SSLContext.getInstance("TLS");
		sslContext.init(keyManagers, trustManagers, null);
		return sslContext.getSocketFactory();
	}

	public static SSLServerSocketFactory createSecureTLSServerFactory(KeyStore keystore, char[] password) throws KeyManagementException, NoSuchAlgorithmException, UnrecoverableKeyException, KeyStoreException {
		return createSecureTLSServerFactory(keystore, null, password);
	}
	
	public static SSLServerSocketFactory createSecureTLSServerFactory(KeyStore keystore, KeyStore truststore, char[] password) throws KeyManagementException, NoSuchAlgorithmException, UnrecoverableKeyException, KeyStoreException {
		KeyManagerFactory keymanagerFactory = KeyManagerFactory.getInstance("PKIX");
		keymanagerFactory.init(keystore, password);
		TrustManagerFactory trustmanagerFactory = null;
		if (truststore != null) {
			trustmanagerFactory = TrustManagerFactory.getInstance("PKIX");
			trustmanagerFactory.init(truststore);
		}
		return createSecureTLSServerFactory(keymanagerFactory.getKeyManagers(), trustmanagerFactory == null ? null : trustmanagerFactory.getTrustManagers());
	}

	public static SSLSocketFactory createSecureTLSFactory(KeyStore truststore) throws KeyManagementException, NoSuchAlgorithmException, KeyStoreException {
		try {
			return createSecureTLSFactory(null, truststore, null);
		} catch (UnrecoverableKeyException e) {
			throw new RuntimeException(e); // this should never happen without any keystore
		}
	}
	
	public static SSLSocketFactory createSecureTLSFactory(KeyStore keystore, KeyStore truststore, char[] password) throws KeyManagementException, NoSuchAlgorithmException, KeyStoreException, UnrecoverableKeyException {
		KeyManagerFactory keymanagerFactory = null;
		if (keystore != null) {
			keymanagerFactory = KeyManagerFactory.getInstance("PKIX");
			keymanagerFactory.init(keystore, password);
		}
		TrustManagerFactory trustmanagerFactory = TrustManagerFactory.getInstance("PKIX");
		trustmanagerFactory.init(truststore);
		return createSecureTLSFactory(keymanagerFactory == null ? null : keymanagerFactory.getKeyManagers(), trustmanagerFactory.getTrustManagers());
	}
	
	public static SSLServerSocketFactory createSecureTLSServerFactory(File keystoreFile, char[] password) throws KeyManagementException, UnrecoverableKeyException, NoSuchAlgorithmException, KeyStoreException, CertificateException, IOException {
		KeyStore combinedStore = KeyStore.getInstance(keystoreFile, password);
		return createSecureTLSServerFactory(combinedStore, combinedStore, password);
	}
	
	public static SSLSocketFactory createSecureTLSFactory(File truststoreFile, char[] password) throws KeyStoreException, NoSuchAlgorithmException, CertificateException, IOException, KeyManagementException, UnrecoverableKeyException {
		KeyStore combinedStore = KeyStore.getInstance(truststoreFile, password);
		return createSecureTLSFactory(combinedStore, combinedStore, password);
	}
	
}
