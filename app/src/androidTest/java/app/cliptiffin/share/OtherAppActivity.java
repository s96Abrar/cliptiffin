package app.cliptiffin.share;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Stands in for WhatsApp and for the phone's player: takes what is shared with it or opened in it, in a process and with a user id of its own, and tells the test what
 * it could do with it. In Java, because Kotlin's library is in the app's APK and not in this one.
 */
public final class OtherAppActivity extends Activity {
    public static final String REPLY = "reply";
    /** A second address that was never shared. */
    public static final String OTHER = "other";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        Bundle answer = new Bundle();
        answer.putInt("uid", android.os.Process.myUid());
        answer.putString("action", intent.getAction());
        answer.putString("type", intent.getType());
        answer.putString("text", intent.getStringExtra(Intent.EXTRA_TEXT));
        // Shared comes as an extra, opened as the address of the intent itself.
        Uri shared = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (shared == null) shared = intent.getData();
        if (shared != null) {
            answer.putString("read", read(shared));
            answer.putString("write", write(shared));
        }
        Uri other = intent.getParcelableExtra(OTHER);
        if (other != null) answer.putString("readOther", read(other));
        Messenger reply = intent.getParcelableExtra(REPLY);
        Message message = Message.obtain();
        message.setData(answer);
        try {
            reply.send(message);
        } catch (RemoteException gone) {
            // The test has ended.
        }
        finish();
    }

    /** The number of bytes, or the name of what went wrong. */
    private String read(Uri address) {
        try (InputStream in = getContentResolver().openInputStream(address)) {
            byte[] piece = new byte[8192];
            long all = 0;
            for (int n = in.read(piece); n >= 0; n = in.read(piece)) all += n;
            return Long.toString(all);
        } catch (Exception e) {
            return e instanceof SecurityException ? "refused" : e.getClass().getSimpleName();
        }
    }

    /** Only opens it: "wa" would add nothing and cut nothing off. */
    private String write(Uri address) {
        try (OutputStream out = getContentResolver().openOutputStream(address, "wa")) {
            return "open";
        } catch (Exception e) {
            return e instanceof SecurityException ? "refused" : e.getClass().getSimpleName();
        }
    }
}
