// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport;
public interface Transformer<T, U> { U apply(T value); }
