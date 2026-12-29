package de.m_marvin.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;

import javax.net.ssl.SSLException;

import de.m_marvin.misc.RawByteArrayOutputStream;
import de.m_marvin.simplelogging.Log;

public class HttpServer {
	
	public static final int DEFAULT_TIMEOUT = 10000;
	public static final int DEFAULT_HEADER_LIMIT = 16384;
	
	protected final int receptionTimeout;
	protected final int httpHeaderLimit;
	
	protected final Executor threadpool;
	protected final ServerSocket serverSocket;
	protected final Thread handleThread;
	protected HttpRequestHandler requestHandler;
	
	public HttpServer(ServerSocket socket, HttpRequestHandler handler) {
		this(socket);
		setRequestHandler(handler);
	}
	
	public HttpServer(ServerSocket socket, Executor threadpool, HttpRequestHandler handler) {
		this(socket, threadpool);
		setRequestHandler(handler);
	}
	
	public HttpServer(ServerSocket socket, int timeout, HttpRequestHandler handler) {
		this(socket, timeout);
		setRequestHandler(handler);
	}
	
	public HttpServer(ServerSocket socket, int timeout, Executor threadpool, HttpRequestHandler handler) {
		this(socket, timeout, threadpool);
		setRequestHandler(handler);
	}

	public HttpServer(ServerSocket socket, int timeout, int headerLimit, Executor threadpool, HttpRequestHandler handler) {
		this(socket, timeout, headerLimit, threadpool);
		setRequestHandler(handler);
	}
	
	public HttpServer(ServerSocket socket) {
		this(socket, DEFAULT_TIMEOUT);
	}
	
	public HttpServer(ServerSocket socket, Executor threadpool) {
		this(socket, DEFAULT_TIMEOUT, threadpool);
	}
	
	public HttpServer(ServerSocket socket, int timeout) {
		this(socket, timeout, ForkJoinPool.commonPool());
	}
	
	public HttpServer(ServerSocket socket, int timeout, Executor threadpool) {
		this(socket, timeout, DEFAULT_HEADER_LIMIT, threadpool);
	}

	public HttpServer(ServerSocket socket, int timeout, int headerLimit, Executor threadpool) {
		this.serverSocket = socket;
		this.receptionTimeout = timeout;
		this.httpHeaderLimit = headerLimit;
		this.threadpool = threadpool;
		
		this.handleThread = new Thread(this::handleRequests, "HTTP Request Handler");
		this.handleThread.setDaemon(true);
		this.handleThread.start();
	}

	public void setRequestHandler(HttpRequestHandler requestHandler) {
		this.requestHandler = requestHandler;
	}
	
	public void close() throws IOException {
		this.serverSocket.close();
	}
	
	public boolean isClosed() {
		return this.serverSocket.isClosed();
	}
	
	protected void handleRequests() {
		while (!this.serverSocket.isClosed()) {
			try {
				Socket clientSocket = this.serverSocket.accept();
				this.threadpool.execute(() -> handleClient(clientSocket));
			} catch (Throwable e) {
				if (!this.serverSocket.isClosed())
					Log.defaultLogger().warnt("HTTPServer", "Exception while accepting request!", e);
			}
		}
	}
	
	protected void handleClient(Socket clientSocket) {
		try {
			clientSocket.setSoTimeout(this.receptionTimeout);
			String requestHeader = readHttpHeader(clientSocket.getInputStream());
			HttpResponseInfo response = requestHeader != null ?
					handleHttpRequest(requestHeader, clientSocket.getInputStream()) :
					new HttpResponseInfo(HttpCode.PAYLOAD_TOO_LARGE, "Header too Large", null);
			if (response != null) {
				response.defaultAdditionalInfo("Connection", "close"); // we don't support keep-alive yet
				String responseHeader = makeHttpHeader(response);
				writeHttpHeader(clientSocket, responseHeader);
				if (response.getContentSource().isPresent()) {
					try {
						response.getContentSource().get().transferTo(clientSocket.getOutputStream());
						response.getContentSource().get().close();
					} catch (IOException e) {
						Log.defaultLogger().warnt("HTTPServer", "Unable to transfer all payload bytes!", e);
						return;
					}
				}
				// Prevent the socket from being closed if the application requests it.
				// From this point onward, all control over this socket is transfered to the application.
				// No further attempts to close, send or write to/from this socket will be made by the HTTP server!
				if (!response.freeSocket(clientSocket)) clientSocket = null;
			}
		} catch (SocketTimeoutException e) {
			// client issue, not our problem xD
		} catch (SSLException | SocketException e) {
			// only log if ssl debug mode enable, otherwise it just clutters the logs
			if ("ssl".equals(System.getProperty("javax.net.debug")))
				Log.defaultLogger().warn("Handshake failed on client Socket: %s", clientSocket.getRemoteSocketAddress(), e);
		} catch (IOException e) {
			Log.defaultLogger().warnt("HTTPServer", "IOException on client Socket: %s", clientSocket.getRemoteSocketAddress(), e);
		} finally {
			try {
				if (clientSocket != null)
					clientSocket.close();
			} catch (IOException e) {
				Log.defaultLogger().warnt("HTTPServer", "Could not close client Socket: %s", clientSocket.getRemoteSocketAddress(), e);
			}
		}
	}
	
	protected String readHttpHeader(InputStream stream) throws IOException {
		RawByteArrayOutputStream buffer = new RawByteArrayOutputStream();
		do {
			buffer.write(stream.read());
			if (buffer.size() > this.httpHeaderLimit)
				return null;
		} while (buffer.toByteArray().length < 4 || 
				buffer.getBuffer()[buffer.size() - 4] != '\r' || 
				buffer.getBuffer()[buffer.size() - 3] != '\n' || 
				buffer.getBuffer()[buffer.size() - 2] != '\r' || 
				buffer.getBuffer()[buffer.size() - 1] != '\n');
		return new String(buffer.toByteArray(), StandardCharsets.ISO_8859_1);
	}
	
	protected void writeHttpHeader(Socket currentSocket, String header) throws IOException {
		currentSocket.getOutputStream().write(header.getBytes(StandardCharsets.UTF_8));
	}
	
	protected HttpResponseInfo handleHttpRequest(String httpMessage, InputStream payloadStream) throws IOException {
		
		String[] messageLines = httpMessage.split("\\R");
		String[] headerLine = messageLines[0].split(" ");
		
		HttpRequest requestType = HttpRequest.fromName(headerLine[0]);
		
		if (requestType == null) {
			Log.defaultLogger().warnt("HTTPServer", "received invalid http request: %s (first 100 characters)", httpMessage.substring(0, Math.min(100, httpMessage.length())));
			return null;
		}
		
		PathInfo resourcePath = new PathInfo(headerLine[1]);
		String protocollTag = headerLine[2];
		
		Map<String, String> attributes = new LinkedHashMap<>();
		int i;
		for (i = 1; i < messageLines.length; i++) {
			String messageLine = messageLines[i];
			if (messageLine.isEmpty() || (messageLine.length() == 1 && messageLine.endsWith("\r"))) break;
			String[] infoLine = messageLine.split(": ");
			if (infoLine.length == 2) {
				attributes.put(infoLine[0], infoLine[1]);
			} else {
				Log.defaultLogger().warnt("HTTPServer", "Received invalid http header info line: " + messageLine);
			}
		}
		
		int payloadLen = getPayloadLength(attributes);
		
		if (this.requestHandler != null)
			return this.requestHandler.handleRequest(requestType, resourcePath, attributes, payloadLen, protocollTag, payloadStream);
		else
			return new HttpResponseInfo(HttpCode.INTERNAL_SERVER_ERROR, "No Handler", null);
		
	}
	
	protected int getPayloadLength(Map<String, String> additionalInfo) throws IOException {
		if (additionalInfo.containsKey("Content-Length")) {
			try {
				return Integer.parseInt(additionalInfo.get("Content-Length"));
			} catch (NumberFormatException e) {
				Log.defaultLogger().warnt("HTTPServer", "Received invalid argument for Content-Length: " + additionalInfo.get("Content-Length"));
			}
		}
		return 0;
	}
	
	protected String makeHttpHeader(HttpResponseInfo response) {
		StringBuilder messageBuilder = new StringBuilder();
		messageBuilder.append(response.getProtocolTag()).append(" ").append(response.getResponseCode().code()).append(" ").append(response.getResponseMessage()).append("\r\n");
		for (String key : response.getAttributes().keySet()) {
			messageBuilder.append(key).append(": ").append(response.getAttributes().get(key)).append("\r\n");
		}
		messageBuilder.append("\r\n");
		return messageBuilder.toString();
	}
	
}
