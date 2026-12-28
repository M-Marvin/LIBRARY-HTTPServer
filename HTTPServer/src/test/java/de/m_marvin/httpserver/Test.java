package de.m_marvin.httpserver;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.UnrecoverableKeyException;
import java.security.cert.CertificateException;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HttpsURLConnection;

import de.m_marvin.http.HttpCode;
import de.m_marvin.http.HttpRequestHandler.DefaultHttpRequestHandler;
import de.m_marvin.http.HttpResponseInfo;
import de.m_marvin.http.HttpServer;
import de.m_marvin.http.SocketFactoryUtility;
import de.m_marvin.simplelogging.Log;
import de.m_marvin.simplelogging.impl.SynchronizedLogger;
import de.m_marvin.websocket.WebSocket;
import de.m_marvin.websocket.WebSocketCode;
import de.m_marvin.websocket.WebSocketUtility;

public class Test {
	
	public static final String HTML_FOLDER = "/web";
	
	public static void main(String[] args) throws URISyntaxException, InterruptedException, NoSuchAlgorithmException, KeyManagementException, UnrecoverableKeyException, KeyStoreException, CertificateException, IOException {

		File runDir = new File(Test.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
		
		URL url = URI.create("https://homeassistant.local/api/websocket").toURL();
		HttpsURLConnection httpConnection = (HttpsURLConnection) url.openConnection();
		char[] password = "81195HA".toCharArray();
		
		httpConnection.setSSLSocketFactory(SocketFactoryUtility.createSecureTLSFactory(new File(runDir, "../run/homeassistant-trust.pfx"), password));
		httpConnection.setRequestMethod("GET");
		httpConnection.setRequestProperty("Upgrade", "WebSocket");
		
		httpConnection.connect();
		
		System.out.println(httpConnection.getResponseCode() + " " + httpConnection.getResponseMessage());
		
		System.exit(0);
		
		File certificateFile = new File(runDir, "../run/keystore.pfx");
		
		try {
//			HttpServer server = new HttpServer(SocketFactoryUtility.createStandardServerFactory().createServerSocket(80));
			HttpServer server = new HttpServer(SocketFactoryUtility.createSecureTLSServerFactory(certificateFile, password).createServerSocket(443));
			
			Log.setDefaultLogger(new SynchronizedLogger(Log.defaultLogger()));
			
			DefaultHttpRequestHandler handler = new DefaultHttpRequestHandler();
			handler.setGetHandler((path, attributes) -> {
				
				if (path.getPath().startsWith("/websock")) {
					
					HttpResponseInfo response = WebSocketUtility.verifyUpgradeHttpSocket(attributes, "logs");
					
					if (response.getResponseCode() == HttpCode.SWITCHING_PROTOCOLS) {

						response.keepSocket().thenAccept(socket -> {
							
							try {
								
								WebSocket webSocket = new WebSocket(socket, true);
								String line = webSocket.readLine();
								System.out.println(line);
								String pong = new String(webSocket.sendPing("PING PING".getBytes()).orTimeout(1, TimeUnit.SECONDS).join());
								System.out.println(pong);
								webSocket.sendText("Hello World");
								webSocket.closeSocket(WebSocketCode.CLOSE_NORMALY, "Bye");
								
							} catch (IOException e) {
								e.printStackTrace();
							} catch (InterruptedException e) {
								// TODO Auto-generated catch block
								e.printStackTrace();
							}
							
						});
						
					}
					
					return response;
					
				}
				
				InputStream pageSource = Test.class.getResourceAsStream(HTML_FOLDER + path.getPath());
				return new HttpResponseInfo(pageSource == null ? HttpCode.NOT_FOUND : HttpCode.OK, pageSource == null ? "Not found!" : "OK", pageSource);
			});
			
			server.setRequestHandler(handler);
			
			Thread.sleep(600000000);
			
			server.close();
		} catch (IOException e) {
			e.printStackTrace();
		}
		
	}
	
}
