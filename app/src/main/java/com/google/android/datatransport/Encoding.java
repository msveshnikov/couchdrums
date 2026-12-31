// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport;
public final class Encoding {
    private Encoding() {}
    public static Encoding of(String name) { return new Encoding(); }
}
