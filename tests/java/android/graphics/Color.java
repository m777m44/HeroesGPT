package android.graphics;
public final class Color {
    public static int parseColor(String value) { return (int)Long.parseLong(value.substring(1), 16); }
}
