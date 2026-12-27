# Names stay as they are. Android keeps the state of open screens over an update, and finds its classes by name. And
# without secrets in the code, there is no reason to make a crash report unreadable.
-dontobfuscate

# Google's library for Gemini Nano finds this by its name in the manifest, and makes it with a constructor that nothing else
# calls. Its own rules keep the class, but not that. Without it, turning Nano on crashes a release, but not a test build.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
