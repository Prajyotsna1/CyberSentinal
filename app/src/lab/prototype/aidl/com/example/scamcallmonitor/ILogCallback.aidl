package com.example.scamcallmonitor;

interface ILogCallback {
    void onLogEvent(String level, String tag, String message, String throwableStackTrace);
}
