package dev.djabari.growingexpensetracker

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.AiProvider
import dev.djabari.growingexpensetracker.ai.ChosenProvider
import dev.djabari.growingexpensetracker.ai.ConnectedLineAssistant
import dev.djabari.growingexpensetracker.ai.InterfaceDesigner
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.ai.KeystoreVault
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.assistant.AndroidFunctionList
import dev.djabari.growingexpensetracker.assistant.AssetLayouts
import dev.djabari.growingexpensetracker.assistant.Assistant
import dev.djabari.growingexpensetracker.assistant.PhoneAssistantNotifier
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.PublicRates
import dev.djabari.growingexpensetracker.data.RateKeeper
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.lock.AndroidLock
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.nano.GeminiNano
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.receipts.Originals
import dev.djabari.growingexpensetracker.receipts.PlayTextReader
import dev.djabari.growingexpensetracker.receipts.ReceiptScanner
import dev.djabari.growingexpensetracker.receipts.TextReader
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.reminders.PhoneAlarm
import dev.djabari.growingexpensetracker.reminders.PhoneNotifier
import dev.djabari.growingexpensetracker.settings.AppSettingsDesk
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.ChosenFolder
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.GoogleDrive
import dev.djabari.growingexpensetracker.transfer.PlayDriveKey
import dev.djabari.growingexpensetracker.ui.form.ReceiptTools
import dev.djabari.growingexpensetracker.ui.read
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** For work that must go on when a screen closes. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

/**
 * How the parts are built that the whole app shares. There is one of each, because they hold the current data in memory.
 * The classes themselves know nothing of this, so a test builds them with what it needs.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    @AppScope
    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder<AppDatabase>(context, "expenses.db").setDriver(AndroidSQLiteDriver()).build()

    @Provides
    @Singleton
    fun store(database: AppDatabase): LedgerStore = LedgerStore(database)

    @Provides
    @Singleton
    fun attachments(@ApplicationContext context: Context) = AttachmentStore(File(context.filesDir, AttachmentStore.FOLDER))

    @Provides
    @Singleton
    fun originals(@ApplicationContext context: Context) = Originals(context)

    @Provides
    @Singleton
    fun textReader(@ApplicationContext context: Context): TextReader = PlayTextReader(context)

    @Provides
    @Singleton
    fun receipts(attachments: AttachmentStore, reader: TextReader, originals: Originals) = ReceiptTools(ReceiptScanner(attachments, reader, originals), originals)

    @Provides
    @Singleton
    fun rates(store: LedgerStore): RateKeeper = RateKeeper(store, PublicRates)

    @Provides
    @Singleton
    fun interfaces(database: AppDatabase): InterfaceStore = InterfaceStore(database)

    @Provides
    @Singleton
    fun vault(@ApplicationContext context: Context): KeyVault = KeystoreVault(context)

    @Provides
    @Singleton
    fun provider(@ApplicationContext context: Context, vault: KeyVault): AiProvider = ChosenProvider(vault) { use ->
        // Counts only, never what was said, and only in debug builds.
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Log.d("AI", "$use")
    }

    @Provides
    fun assistant(provider: AiProvider): LineAssistant = ConnectedLineAssistant(provider)

    @Provides
    @Singleton
    fun nano(@ApplicationContext context: Context, @AppScope scope: CoroutineScope): Nano =
        Nano(context.getSharedPreferences(Nano.STORE, Context.MODE_PRIVATE), GeminiNano(context), scope)

    @Provides
    fun desk(store: LedgerStore, backup: AutoBackup, cloud: CloudBackup, nano: Nano, reminders: BillReminders, quickEntry: QuickEntrySettings): SettingsDesk =
        AppSettingsDesk(store, backup, cloud, nano, reminders, quickEntry)

    @Provides
    @Singleton
    fun chat(
        @ApplicationContext context: Context, database: AppDatabase, interfaces: InterfaceStore, provider: AiProvider, store: LedgerStore,
        @AppScope scope: CoroutineScope, desk: SettingsDesk,
    ): AiChat = AiChat(database, interfaces, InterfaceDesigner(provider, ReadyLayout.BASIC.read(context.assets)), { store.book.value ?: Book() }, scope, desk)

    @Provides
    @Singleton
    fun backup(@ApplicationContext context: Context): AutoBackup =
        AutoBackup(context.getSharedPreferences(AutoBackup.STORE, Context.MODE_PRIVATE), ChosenFolder(context))

    @Provides
    @Singleton
    fun cloud(@ApplicationContext context: Context): CloudBackup {
        // What the user calls this phone, to tell backups of several phones apart.
        val device = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL
        return CloudBackup(context.getSharedPreferences(CloudBackup.STORE, Context.MODE_PRIVATE), GoogleDrive(PlayDriveKey(context), device))
    }

    @Provides
    @Singleton
    fun lock(@ApplicationContext context: Context) =
        AppLock(context.getSharedPreferences(AppLock.STORE, Context.MODE_PRIVATE), AndroidLock(context), SystemClock::elapsedRealtime)

    @Provides
    @Singleton
    fun phoneAssistant(@ApplicationContext context: Context, store: LedgerStore, payments: PaymentInbox, desk: SettingsDesk, interfaces: InterfaceStore, lock: AppLock, @AppScope scope: CoroutineScope): Assistant =
        Assistant(
            context.getSharedPreferences(Assistant.STORE, Context.MODE_PRIVATE), store, payments, desk, interfaces, AssetLayouts(context), AndroidFunctionList(context), PhoneAssistantNotifier(context) { lock.isOn.value },
            {
                lock.check()
                lock.isLocked.value
            },
            scope,
        )

    @Provides
    @Singleton
    fun quickEntry(@ApplicationContext context: Context) = QuickEntrySettings(context.getSharedPreferences(QuickEntrySettings.STORE, Context.MODE_PRIVATE))

    @Provides
    @Singleton
    fun reminders(@ApplicationContext context: Context, lock: AppLock): BillReminders =
        BillReminders(context.getSharedPreferences(BillReminders.STORE, Context.MODE_PRIVATE), PhoneAlarm(context), PhoneNotifier(context) { lock.isOn.value })

    @Provides
    @Singleton
    fun payments(@ApplicationContext context: Context, database: AppDatabase, store: LedgerStore): PaymentInbox =
        PaymentInbox(database, context.getSharedPreferences(PaymentInbox.STORE, Context.MODE_PRIVATE)) {
            store.load()
            store.book.value?.currencies.orEmpty()
        }
}
