# Keep Termux native JNI bridges intact
-keep class com.termux.terminal.JNI { *; }
-keep class com.termux.terminal.TerminalSession { *; }
-keep class com.termux.view.TerminalView { *; }
