package dev.ubox.pocketenv.util;

public final class AndroidCompat {
  private AndroidCompat() {}

  public static boolean supportsManagedExternalStorage(int sdkInt) {
    return sdkInt >= 30;
  }

  public static boolean supportsForegroundServiceType(int sdkInt) {
    return sdkInt >= 29;
  }

  public static boolean supportsSpecialForegroundService(int sdkInt) {
    return sdkInt >= 34;
  }
}
