package com.yehleh.aislesense

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yehleh.aislesense.data.db.AppDatabase
import com.yehleh.aislesense.data.db.SeedCallback

fun inMemoryDb(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .addCallback(SeedCallback)
        .allowMainThreadQueries()
        .build()
