# Necessario a Gson per tipi generici, annotazioni e classi annidate
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Modelli Room / Gson
-keep class it.franco.canzoniere.data.** { *; }
-keepclassmembers enum it.franco.canzoniere.data.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep difensivo ViewModel
-keepclassmembers class it.franco.canzoniere.ui.viewmodel.CanzoniereViewModel {
    public <init>(android.app.Application);
}
