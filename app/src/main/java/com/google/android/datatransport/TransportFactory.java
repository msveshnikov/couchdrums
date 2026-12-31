// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport;
public interface TransportFactory {
    <T> Transport<T> getTransport(String name, Class<T> type, Encoding encoding, Transformer<T, byte[]> transformer);
}
