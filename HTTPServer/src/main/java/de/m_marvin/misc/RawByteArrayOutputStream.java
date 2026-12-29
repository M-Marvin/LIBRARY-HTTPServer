package de.m_marvin.misc;

import java.io.ByteArrayOutputStream;

public class RawByteArrayOutputStream extends ByteArrayOutputStream {
	
	public byte[] getBuffer() {
		return this.buf;
	}
	
}
