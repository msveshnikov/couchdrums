// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport;
public interface Transport<T> { void send(Event<T> event); }
