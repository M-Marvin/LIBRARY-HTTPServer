package de.m_marvin.http;

import java.io.InputStream;
import java.util.Map;

import de.m_marvin.simplelogging.Log;

public interface HttpRequestHandler {
	
	public HttpResponseInfo handleRequest(HttpRequest requestType, PathInfo resourcePath, Map<String, String> attributes, int payloadLen, String protocollTag, InputStream payloadStream);
	
	public static class DefaultHttpRequestHandler implements HttpRequestHandler {
		
		@Override
		public HttpResponseInfo handleRequest(HttpRequest requestType, PathInfo resourcePath, Map<String, String> attributes, int payloadLen, String protocollTag, InputStream payloadStream) {
			switch (requestType) {
			case GET:
				return handleGet(resourcePath, attributes, false);
			case HEADER:
				return handleGet(resourcePath, attributes, true);
			case PUT:
				return handlePut(resourcePath, attributes, payloadLen, payloadStream);
			case POST:
				return handlePost(resourcePath, attributes, payloadLen, payloadStream);
			case DELETE:
				return handleDelete(resourcePath, attributes);
			default:
				Log.defaultLogger().warnt("HTTPServer", "Received invalid HTTP package!");
				return new HttpResponseInfo(HttpCode.BAD_REQUEST, "Invalid Method", null);
			}
		}
		
		@FunctionalInterface
		public static interface GetRequestHandler {
			public HttpResponseInfo handleRequest(PathInfo path, Map<String, String> attributes);
		}

		@FunctionalInterface
		public static interface PutRequestHandler {
			public HttpResponseInfo handleRequest(PathInfo path, Map<String, String> attributes, int contentLength, InputStream contentStream);
		}

		@FunctionalInterface
		public static interface DelRequestHandler {
			public HttpResponseInfo handleRequest(PathInfo path, Map<String, String> attributes);
		}
		
		protected GetRequestHandler getHandler;
		
		public void setGetHandler(GetRequestHandler getHandler) {
			this.getHandler = getHandler;
		}

		protected PutRequestHandler postHandler;
		
		public void setPostHandler(PutRequestHandler postHandler) {
			this.postHandler = postHandler;
		}

		protected DelRequestHandler deleteHandler;
		
		public void setDeleteHandler(DelRequestHandler deleteHandler) {
			this.deleteHandler = deleteHandler;
		}

		protected PutRequestHandler putHandler;
		
		public void setPutHandler(PutRequestHandler putHandler) {
			this.putHandler = putHandler;
		}
		
		public HttpResponseInfo handleGet(PathInfo resourcePath, Map<String, String> attributes, boolean onlyHeader) {
			if (this.getHandler == null) return new HttpResponseInfo(HttpCode.NOT_IMPLEMENTED, "No Handler", null);
			return this.getHandler.handleRequest(resourcePath, attributes);
		}
		
		public HttpResponseInfo handlePost(PathInfo resourcePath, Map<String, String> attributes, int contentLength, InputStream contentStream) {
			if (this.postHandler == null) return new HttpResponseInfo(HttpCode.NOT_IMPLEMENTED, "No Handler", null);
			return this.postHandler.handleRequest(resourcePath, attributes, contentLength, contentStream);
		}
		
		public HttpResponseInfo handlePut(PathInfo resourcePath, Map<String, String> attributes, int contentLength, InputStream contentStream) {
			if (this.putHandler == null) return new HttpResponseInfo(HttpCode.NOT_IMPLEMENTED, "No Handler", null);
			 return this.putHandler.handleRequest(resourcePath, attributes, contentLength, contentStream);
		}
		
		public HttpResponseInfo handleDelete(PathInfo resourcePath, Map<String, String> attributes) {
			if (this.deleteHandler == null) return new HttpResponseInfo(HttpCode.NOT_IMPLEMENTED, "No Handler", null);
			return this.deleteHandler.handleRequest(resourcePath, attributes);
		}
		
	}
	
}
