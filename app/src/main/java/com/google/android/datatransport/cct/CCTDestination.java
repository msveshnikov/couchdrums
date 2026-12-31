// Stands in for Google's statistics transport, which MediaPipe starts by itself. Everything is thrown away here.
package com.google.android.datatransport.cct;
public final class CCTDestination implements com.google.android.datatransport.runtime.Destination {
    public static final CCTDestination INSTANCE = new CCTDestination();
}
