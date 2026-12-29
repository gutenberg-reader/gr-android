# The reader bridge is called from JavaScript by name.
-keepclassmembers class com.gutenbergreader.ui.reader.ReaderBridge {
    @android.webkit.JavascriptInterface <methods>;
}
