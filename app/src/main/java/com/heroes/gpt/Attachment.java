package com.heroes.gpt;

/** مرفق محلي تم اختياره عبر SAF. لا يُقرأ أكثر من 1 GB للفحص. */
public class Attachment {
    public String uri;
    public String name;
    public String mime = "";
    public long size = -1;

    public String label() {
        return name + (size >= 0 ? " · " + AppLimits.humanSize(size) : "");
    }
}