package cvapps.simplestickies;

import android.accounts.Account;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.ClearTokenRequest;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.CommonStatusCodes;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Optional sync through the user's own Google Drive. Nothing here runs, and no network is used, until they sign in.
 * Public methods are called on the main thread; network work happens on one background thread.
 */
final class Sync {
    static final int REQ_SIGN_IN = 41;
    static final int OFF = 0, IDLE = 1, RUNNING = 2, OFFLINE = 3, FAILED = 4, SIGN_IN_AGAIN = 5;

    private static final String TAG = "SimpleStickiesSync";
    private static final String SCOPE = "https://www.googleapis.com/auth/drive.appdata";
    private static final String KEY_EMAIL = "email", KEY_LAST = "last", KEY_SEEN = "seen";

    interface Listener {
        /** Put any half-typed text into the store before it is compared with the cloud. */
        void beforeMerge();

        void onNotesChanged(Set<Long> ids);

        /** Theme or colors were changed on another phone. */
        void onSettingsChanged();

        void onSyncState();

        void onSignInFailed(String why);
    }

    interface Done {
        void done(boolean retry);
    }

    private static Sync sInstance;

    private final Context app;
    private final SharedPreferences prefs;
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayList<Done> waiting = new ArrayList<>();
    private Listener listener;
    private int state;
    private boolean running, again, signingIn;
    /** Changes on every sign-in and sign-out, so a sync that is already in flight can tell it is outdated. */
    private volatile int session;

    static synchronized Sync get(Context c) {
        if (sInstance == null) sInstance = new Sync(c.getApplicationContext());
        return sInstance;
    }

    private Sync(Context app) {
        this.app = app;
        prefs = app.getSharedPreferences("sync", Context.MODE_PRIVATE);
        state = email() == null ? OFF : IDLE;
    }

    void setListener(Listener l) {
        listener = l;
    }

    String email() {
        return prefs.getString(KEY_EMAIL, null);
    }

    long lastSync() {
        return prefs.getLong(KEY_LAST, 0);
    }

    int state() {
        return signingIn ? RUNNING : state;
    }

    /** A note was edited. Cheap no-op unless signed in. */
    static void onLocalChange(Context c) {
        if (c.getSharedPreferences("sync", Context.MODE_PRIVATE).getString(KEY_EMAIL, null) != null)
            SyncJob.scheduleSoon(c);
    }

    // ---------------------------------------------------------------- account

    void signIn(Activity a) {
        if (signingIn) return;
        signingIn = true;
        notifyState();
        if (Env.TEST_TOKEN != null) {
            finishSignIn(Env.TEST_TOKEN);
            return;
        }
        AuthorizationRequest req = AuthorizationRequest.builder()
                .setRequestedScopes(Collections.singletonList(new Scope(SCOPE)))
                .setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
                .build();
        Identity.getAuthorizationClient(a).authorize(req).addOnSuccessListener(r -> {
            PendingIntent ask = r.getPendingIntent();
            if (!r.hasResolution() || ask == null) {
                finishSignIn(r.getAccessToken());
                return;
            }
            try {
                a.startIntentSenderForResult(ask.getIntentSender(), REQ_SIGN_IN, null, 0, 0, 0);
            } catch (IntentSender.SendIntentException e) {
                signInFailed(e);
            }
        }).addOnFailureListener(this::signInFailed);
    }

    void onSignInResult(Activity a, Intent data) {
        signingIn = true; // the process may have been restarted while Google's screen was up
        try {
            finishSignIn(Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data).getAccessToken());
        } catch (ApiException e) {
            signInFailed(e);
        }
    }

    private void finishSignIn(String token) {
        if (token == null) {
            signInFailed(new IOException("No access granted"));
            return;
        }
        net.execute(() -> {
            try {
                String email = new Drive(token).email();
                main.post(() -> {
                    signingIn = false;
                    session++;
                    SharedPreferences.Editor e = prefs.edit().putString(KEY_EMAIL, email);
                    if (!email.equals(email())) e.remove(KEY_LAST);
                    e.remove(KEY_SEEN).apply();
                    state = IDLE;
                    SyncJob.schedulePeriodic(app);
                    sync(null);
                });
            } catch (Exception e) {
                main.post(() -> signInFailed(e));
            }
        });
    }

    private void signInFailed(Exception e) {
        signingIn = false;
        Log.w(TAG, "Sign-in failed", e);
        notifyState();
        if (listener == null) return;
        int code = e instanceof ApiException ? ((ApiException) e).getStatusCode() : 0;
        String why;
        if (code == CommonStatusCodes.CANCELED) why = app.getString(R.string.sign_in_cancelled);
        else if (code == CommonStatusCodes.NETWORK_ERROR || (e instanceof IOException && !(e instanceof Drive.HttpError)))
            why = app.getString(R.string.sign_in_offline);
        else if (e instanceof Drive.HttpError)
            why = app.getString(R.string.sign_in_failed, ((Drive.HttpError) e).code);
        else why = app.getString(R.string.sign_in_failed, code);
        listener.onSignInFailed(why);
    }

    /** Stops syncing. Notes stay on this phone and in Drive, and other phones stay signed in. */
    void signOut() {
        session++;
        prefs.edit().clear().apply();
        SyncJob.cancelAll(app);
        state = OFF;
        notifyState();
    }

    // ------------------------------------------------------------------- sync

    void sync(Done done) {
        if (email() == null) {
            if (done != null) done.done(false);
            return;
        }
        if (done != null) waiting.add(done);
        if (running) {
            again = true;
            return;
        }
        running = true;
        again = false;
        state = RUNNING;
        notifyState();
        final int mine = session;
        net.execute(() -> {
            int result;
            try {
                runOnce(mine);
                result = IDLE;
            } catch (Outdated e) {
                result = -1;
            } catch (NeedsUser e) {
                result = SIGN_IN_AGAIN;
            } catch (Exception e) {
                Log.w(TAG, "Sync failed", e);
                boolean network = e instanceof IOException && !(e instanceof Drive.HttpError);
                if (e instanceof ApiException)
                    network = ((ApiException) e).getStatusCode() == CommonStatusCodes.NETWORK_ERROR;
                result = network ? OFFLINE : FAILED;
            }
            final int r = result;
            main.post(() -> finished(mine, r));
        });
    }

    private void finished(int mine, int result) {
        running = false;
        if (mine == session && result >= 0) {
            state = result;
            if (result == IDLE) prefs.edit().putLong(KEY_LAST, System.currentTimeMillis()).apply();
        }
        if (again && email() != null && (mine != session || result == IDLE)) {
            sync(null);
            return;
        }
        ArrayList<Done> l = new ArrayList<>(waiting);
        waiting.clear();
        for (Done d : l) d.done(state == OFFLINE || state == FAILED);
        notifyState();
    }

    /** One round: read the cloud copy, merge it in, write the result back only if it adds something. */
    private void runOnce(int mine) throws Exception {
        String token = token();
        try {
            exchange(new Drive(token), mine);
        } catch (Drive.HttpError e) {
            if (e.code != 401 || Env.TEST_TOKEN != null) throw e;
            // the cached token expired: drop it and try once with a fresh one
            await(() -> Tasks.await(Identity.getAuthorizationClient(app).clearToken(
                    ClearTokenRequest.builder().setToken(token).build()), 30, TimeUnit.SECONDS));
            exchange(new Drive(token()), mine);
        }
    }

    private void exchange(Drive drive, int mine) throws Exception {
        NoteStore store = NoteStore.get(app);
        List<Drive.Remote> files = drive.list();
        boolean dirty = onMain(() -> {
            check(mine);
            if (listener != null) listener.beforeMerge();
            return store.hasUnsyncedChanges();
        });
        // Nothing new on either side: one tiny request was all it took.
        if (!dirty && files.size() == 1 && !files.get(0).md5.isEmpty()
                && files.get(0).md5.equals(prefs.getString(KEY_SEEN, null))) return;

        ArrayList<String> docs = new ArrayList<>();
        for (Drive.Remote f : files) docs.add(drive.download(f.id));
        NoteStore.Merge m = onMain(() -> {
            check(mine);
            if (listener != null) listener.beforeMerge();
            NoteStore.Merge r = store.merge(docs);
            if (listener != null && !r.changed.isEmpty()) listener.onNotesChanged(r.changed);
            if (listener != null && r.settingsChanged) listener.onSettingsChanged();
            return r;
        });

        Drive.Remote now = files.isEmpty() ? null : files.get(0);
        if (now == null) now = drive.create(m.payload);
        else if (m.upload || files.size() > 1) now = drive.update(now.id, m.payload);
        for (int i = 1; i < files.size(); i++) drive.delete(files.get(i).id);

        final String seen = now.md5;
        onMain(() -> {
            check(mine);
            store.markSynced(m);
            // Only remember this version once the merged notes are safely on disk.
            store.afterPersist(() -> main.post(() -> {
                if (mine == session) prefs.edit().putString(KEY_SEEN, seen).apply();
            }));
            return null;
        });
    }

    /** A Drive token for the signed-in account, without showing anything. */
    private String token() throws Exception {
        if (Env.TEST_TOKEN != null) return Env.TEST_TOKEN;
        String email = email();
        if (email == null) throw new Outdated();
        AuthorizationRequest req = AuthorizationRequest.builder()
                .setRequestedScopes(Collections.singletonList(new Scope(SCOPE)))
                .setAccount(new Account(email, "com.google"))
                .build();
        AuthorizationResult r = await(() ->
                Tasks.await(Identity.getAuthorizationClient(app).authorize(req), 30, TimeUnit.SECONDS));
        if (r.hasResolution() || r.getAccessToken() == null) throw new NeedsUser();
        return r.getAccessToken();
    }

    private static <T> T await(Callable<T> c) throws Exception {
        try {
            return c.call();
        } catch (ExecutionException e) {
            throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
        } catch (java.util.concurrent.TimeoutException e) {
            throw new IOException(e);
        }
    }

    private <T> T onMain(Callable<T> c) throws Exception {
        FutureTask<T> t = new FutureTask<>(c);
        main.post(t);
        try {
            return t.get();
        } catch (ExecutionException e) {
            throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
        }
    }

    private void check(int mine) throws Outdated {
        if (mine != session) throw new Outdated();
    }

    private void notifyState() {
        if (listener != null) listener.onSyncState();
    }

    private static final class Outdated extends Exception {
    }

    private static final class NeedsUser extends Exception {
    }
}
