# Room makes its generated databases by reflection, through their no-argument
# constructor. WorkManager keeps its jobs in one (WorkDatabase_Impl).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
