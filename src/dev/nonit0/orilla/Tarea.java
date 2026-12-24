package dev.nonit0.orilla;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Trabajos en segundo plano cuando hay red: el tiempo cada media hora y la versión de la app una vez al día. Sobreviven a los reinicios. */
public class Tarea extends JobService {
    static final int ID = 1, VERSION = 2;

    static void programa(Context c) {
        JobScheduler j = c.getSystemService(JobScheduler.class);
        if (j.getPendingJob(ID) != null) return;
        j.schedule(new JobInfo.Builder(ID, new ComponentName(c, Tarea.class))
            .setPeriodic(30 * Tiempo.MINUTO).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }
    static void quita(Context c) { c.getSystemService(JobScheduler.class).cancel(ID); }

    static void programaVersion(Context c) {
        JobScheduler j = c.getSystemService(JobScheduler.class);
        if (!Version.quiereSola(c) || !Opciones.buscaVersion(c)) { j.cancel(VERSION); return; }
        if (j.getPendingJob(VERSION) != null) return;
        j.schedule(new JobInfo.Builder(VERSION, new ComponentName(c, Tarea.class))
            .setPeriodic(24 * Tiempo.HORA).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }
    /** Devuelve false si hay que volver a intentarlo dentro de un rato. */
    private static boolean version(Context c) {
        if (!Opciones.buscaVersion(c) || !Version.sola(c)) return true;
        if (!Version.mira(c)) return false;
        String v = Version.nueva(c);
        if (v == null || v.equals(Version.prefs(c).getString("fallida", ""))) return true;
        if (Version.delante > 0) return false;
        try { Version.instala(c, false); return true; } catch (java.io.IOException e) { return false; }
    }

    @Override public boolean onStartJob(JobParameters p) {
        if (p.getJobId() == VERSION) {
            new Thread(() -> jobFinished(p, !version(getApplicationContext()))).start();
            return true;
        }
        new Thread(() -> jobFinished(p, !Widget.refresca(getApplicationContext(), Widget.conWidget(getApplicationContext()), true, 15 * Tiempo.MINUTO))).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
}
