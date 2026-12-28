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
import java.util.regex.Pattern;

import de.m_marvin.simplelogging.Log;

public class HttpServer {
	
	public static final int DEFAULT_TIMEOUT = 10000;
	
	protected final int receptionTimeout;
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
		this.serverSocket = socket;
		this.receptionTimeout = timeout;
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
	
	protected void handleClient(Socket currentSocket) {
		try {
			currentSocket.setSoTimeout(this.receptionTimeout);
			String requestHeader = readPackageHeader(currentSocket);
			HttpResponseInfo response = handleMessage(requestHeader, currentSocket.getInputStream());
			if (response != null) {
				String responseHeader = makeMessage(response);
				writePackageHeader(currentSocket, responseHeader);
				if (response.getContentSource().isPresent()) {
					try {
						response.getContentSource().get().transferTo(currentSocket.getOutputStream());
						response.getContentSource().get().close();
					} catch (IOException e) {
						Log.defaultLogger().warnt("HTTPServer", "Unable to transfer all payload bytes!", e);
						return;
					}
				}
				// Prevent the socket from being closed if the application requests it.
				// From this point onward, all control over this socket is transfered to the application.
				// No further attempts to close, send or write to/from this socket will be made by the HTTP server!
				if ( !response.freeSocket(currentSocket)) currentSocket = null;
			}
		} catch (SocketTimeoutException e) {
			try {
				writePackageHeader(currentSocket, makeMessage(new HttpResponseInfo(HttpCode.BAD_REQUEST, "Reception Timeout", null)));
			} catch (IOException e1) {
				Log.defaultLogger().warnt("HTTPServer", "Failed to send timeout response!", e1);
			}
		} catch (SocketException e) {
			Log.defaultLogger().warnt("HTTPServer", "SocketException while handeling ServerSocket!", e);
		} catch (IOException e) {
			Log.defaultLogger().warnt("HTTPServer", "IOException on socket occured!", e);
		} finally {
			try {
				if (currentSocket != null) currentSocket.close();
			} catch (IOException e) {
				Log.defaultLogger().warnt("HTTPServer", "Could not close ServerSocket!", e);
			}
		}
	}
	
	protected String readPackageHeader(Socket currentSocket) throws IOException {
		InputStream reader = currentSocket.getInputStream();
		StringBuilder messageBuilder = new StringBuilder();
		while (true) {
			StringBuilder lineBuffer = new StringBuilder();
			while (true) {
				char character = (char) reader.read();
				boolean isLineBreak = Pattern.matches("\\R", "" + character);
				if (!isLineBreak) {
					lineBuffer.append(character);
				} else {
					reader.read();
					break;
				}
			}
			String line = lineBuffer.toString();
			if (!line.isEmpty() && !(line.length() == 1 && line.contains("\\R") && messageBuilder.length() < 10000)) {
				messageBuilder.append(line).append("\r\n");
			} else {
				break;
			}
		}
		return messageBuilder.toString();
	}
	
	protected void writePackageHeader(Socket currentSocket, String header) throws IOException {
		currentSocket.getOutputStream().write(header.getBytes(StandardCharsets.UTF_8));
	}
	
	protected HttpResponseInfo handleMessage(String httpMessage, InputStream payloadStream) throws IOException {
		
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
	
	protected String makeMessage(HttpResponseInfo response) {
		StringBuilder messageBuilder = new StringBuilder();
		messageBuilder.append(response.getProtocolTag()).append(" ").append(response.getResponseCode().code()).append(" ").append(response.getResponseMessage()).append("\r\n");
		for (String key : response.getAttributes().keySet()) {
			messageBuilder.append(key).append(": ").append(response.getAttributes().get(key)).append("\r\n");
		}
		messageBuilder.append("\r\n");
		return messageBuilder.toString();
	}
	
}
