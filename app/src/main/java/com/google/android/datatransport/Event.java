// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport;
public abstract class Event<T> {
    public static <T> Event<T> ofData(T payload) { return new Event<T>() {}; }
}
