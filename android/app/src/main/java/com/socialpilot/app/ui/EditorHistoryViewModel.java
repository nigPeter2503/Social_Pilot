package com.socialpilot.app.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.repository.EditorHistoryRepository;
import com.socialpilot.app.data.repository.EditorHistoryRepository.History;
import com.socialpilot.app.data.repository.EditorHistoryRepository.RestoreResult;
import java.util.concurrent.Executor;

public final class EditorHistoryViewModel extends AndroidViewModel {
    public record State(History history, boolean loading, boolean restoring) {}
    public record ImagePreview(Bitmap bitmap) {}

    private final EditorHistoryRepository repository;
    private final Executor io;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final MutableLiveData<RestoreResult> restoreResult = new MutableLiveData<>();
    private final MutableLiveData<ImagePreview> imagePreview = new MutableLiveData<>();
    private int historyRequest;
    private int imageRequest;

    public EditorHistoryViewModel(Application application) {
        super(application);
        var app = ((SocialPilotApplication) application).container();
        repository = new EditorHistoryRepository(app.database, app.imageStore);
        io = app.io;
    }

    public LiveData<State> state() { return state; }
    public LiveData<RestoreResult> restoreResult() { return restoreResult; }
    public LiveData<ImagePreview> imagePreview() { return imagePreview; }
    public void dismissRestoreResult() { restoreResult.setValue(null); }

    public void load(String briefId, String channelId) {
        State previous = state.getValue();
        if (previous != null && previous.restoring()) return;
        int request = ++historyRequest;
        state.setValue(new State(previous == null ? null : previous.history(), true, false));
        io.execute(() -> {
            History result;
            try {
                result = repository.load(briefId, channelId);
            } catch (RuntimeException failure) {
                result = null;
            }
            History history = result;
            main.post(() -> {
                if (request == historyRequest) state.setValue(new State(history, false, false));
            });
        });
    }

    public void restore(String briefId, String channelId, String sourceVersionId, History expected) {
        State previous = state.getValue();
        if (previous == null || previous.restoring() || previous.loading()) return;
        int request = ++historyRequest;
        cancelImage();
        state.setValue(new State(previous.history(), false, true));
        io.execute(() -> {
            RestoreResult result = repository.restore(briefId, channelId, sourceVersionId,
                    expected.currentVersionId(), expected.briefUpdatedAt());
            main.post(() -> {
                if (request != historyRequest) return;
                state.setValue(new State(previous.history(), false, false));
                restoreResult.setValue(result);
                load(briefId, channelId);
            });
        });
    }

    public void showImage(String reference) {
        int request = ++imageRequest;
        io.execute(() -> {
            Bitmap decoded;
            try {
                decoded = repository.loadImage(reference);
            } catch (RuntimeException failure) {
                decoded = null;
            }
            Bitmap bitmap = decoded;
            main.post(() -> {
                if (request == imageRequest) {
                    imagePreview.setValue(new ImagePreview(bitmap));
                } else if (bitmap != null) {
                    bitmap.recycle();
                }
            });
        });
    }

    public void cancelImage() {
        imageRequest++;
        imagePreview.setValue(null);
    }

    @Override protected void onCleared() {
        historyRequest++;
        imageRequest++;
    }
}
