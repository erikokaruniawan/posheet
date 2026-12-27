# R8 pada AGP 9 tidak lagi otomatis mempertahankan konstruktor kosong. WorkManager membuat
# kelas-kelas ini lewat refleksi; tanpa aturan ini aplikasi rilis crash saat dibuka.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
