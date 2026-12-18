package app.pellicule.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pellicule.MainActivity
import app.pellicule.PelliculeApp
import app.pellicule.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Analyse des photos qui continue quand on quitte Pellicule, avec une notification discrète (sans son)
 * qui montre où elle en est et permet de l'arrêter. Lancée appli ouverte (Android n'autorise pas à la
 * démarrer depuis l'arrière-plan), elle garde le même rythme ménagé : sur batterie, deux fois plus de
 * repos que de calcul ; téléphone chaud, elle attend qu'il refroidisse ; batterie faible, Android l'arrête.
 * Elle reprend à la prochaine ouverture, ou pendant la charge (IndexWorker).
 */
class IndexNowWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = coroutineScope {
        val app = applicationContext as PelliculeApp
        if (!app.store.ai.value || !app.store.bgIndex.value) return@coroutineScope Result.success()
        // Service au premier plan : sans lui, Android coupe une tâche de fond au bout de 10 min. Refusé
        // (rare : appli déjà en arrière-plan), l'analyse avance quand même jusqu'à cette limite.
        runCatching { setForeground(info(0, 0)) }
        val progress = launch {
            var last = 0L
            app.indexer.state.collect { s ->
                val now = SystemClock.elapsedRealtime()
                if (s.running && now - last >= 3_000) {   // pas plus d'une mise à jour toutes les 3 s
                    last = now
                    runCatching { setForeground(info(s.done, s.total)) }
                }
            }
        }
        try {
            // Photos prises pendant l'analyse : un nouveau tour les prend, jusqu'à ce qu'il ne reste rien
            for (round in 1..5) {
                val all = app.repo.query(trashed = false)
                if (app.indexer.pendingCount(all) == 0) break
                app.indexer.run(all)
            }
        } finally {
            progress.cancel()
        }
        Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(0, 0)

    private fun info(done: Int, total: Int): ForegroundInfo {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Analyse des photos", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Avancement de l'analyse quand Pellicule est fermé"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            })
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = WorkManager.getInstance(ctx).createCancelPendingIntent(id)
        val text = if (total > 0) "$done sur $total photos et vidéos" else "Préparation…"
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Analyse des photos")
            .setContentText(text)
            .setProgress(total.coerceAtLeast(0), done.coerceIn(0, total.coerceAtLeast(0)), total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, "Arrêter", stop)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIFICATION_ID, n)
    }

    companion object {
        private const val NAME = "pellicule-index-now"
        private const val CHANNEL = "analyse"
        private const val NOTIFICATION_ID = 41

        /** À appeler appli ouverte. Déjà en cours : rien ne change (elle prendra les nouvelles photos à son prochain tour). */
        fun start(context: Context) {
            val req = OneTimeWorkRequestBuilder<IndexNowWorker>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, req)
        }

        fun stop(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(NAME) }
    }
}
