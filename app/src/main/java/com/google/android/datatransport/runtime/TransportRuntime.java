// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport.runtime;

import android.content.Context;
import com.google.android.datatransport.*;

public class TransportRuntime {
    private static final TransportRuntime ONE = new TransportRuntime();
    public static void initialize(Context context) {}
    public static TransportRuntime getInstance() { return ONE; }
    public TransportFactory newFactory(Destination destination) {
        return new TransportFactory() {
            @Override public <T> Transport<T> getTransport(String name, Class<T> type, Encoding encoding, Transformer<T, byte[]> transformer) { return event -> {}; }
        };
    }
}
