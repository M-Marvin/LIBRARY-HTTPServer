package de.m_marvin.http;

import java.io.InputStream;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class HttpResponseInfo {
	
	protected String protocolTag = "HTTP/1.1";
	protected HttpCode responseCode;
	protected String responseMessage;
	protected Map<String, String> attributes = new LinkedHashMap<>();
	protected Optional<InputStream> contentSource;
	protected CompletableFuture<Socket> keepSocket = null;

	public HttpResponseInfo(String protocolTag, HttpCode code, String message, InputStream contentSource) {
		this(code, message, contentSource);
		this.protocolTag = protocolTag;
	}

	public HttpResponseInfo(HttpCode code, String message, InputStream contentSource) {
		this.responseCode = code;
		this.responseMessage = message;
		this.contentSource = Optional.ofNullable(contentSource);
	}

	public HttpResponseInfo defaultAdditionalInfo(String key, Object value) {
		if (!this.attributes.containsKey(key))
			this.attributes.put(key, value.toString());
		return this;
	}
	
	public HttpResponseInfo addAdditionalInfo(String key, Object value) {
		this.attributes.put(key, value.toString());
		return this;
	}
	
	public CompletableFuture<Socket> keepSocket() {
		this.keepSocket = new CompletableFuture<Socket>();
		return this.keepSocket;
	}
	
	public String getProtocolTag() {
		return protocolTag;
	}
	
	public HttpCode getResponseCode() {
		return responseCode;
	}
	
	public String getResponseMessage() {
		return responseMessage;
	}
	
	public Map<String, String> getAttributes() {
		return attributes;
	}
	
	public Optional<InputStream> getContentSource() {
		return contentSource;
	}
	
	public boolean freeSocket(Socket socket) {
		if (this.keepSocket == null)
			return true;
		this.keepSocket.complete(socket);
		return false;
	}
	
}
