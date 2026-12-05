package com.example

import android.app.Application
import com.example.data.db.KeyboardDataRepository
import com.example.data.db.KeyboardDatabase
import com.example.data.prefs.PreferencesRepository
import com.example.data.prefs.keyboardDataStore
import com.example.translation.TranslationManager

class KeyboardApplication : Application() {

    val database: KeyboardDatabase by lazy { KeyboardDatabase.create(this) }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(keyboardDataStore)
    }

    val dataRepository: KeyboardDataRepository by lazy {
        KeyboardDataRepository(
            clipboardDao = database.clipboardDao(),
            quickTextDao = database.quickTextDao(),
            learnedWordDao = database.learnedWordDao(),
            emojiUsageDao = database.emojiUsageDao()
        )
    }

    val translationManager: TranslationManager by lazy {
        TranslationManager()
    }
}
