package com.socialpilot.app.data.repository;

import androidx.lifecycle.LiveData;
import com.socialpilot.app.data.local.BriefDao;
import com.socialpilot.app.data.local.BriefDao.BriefSnapshot;
import com.socialpilot.app.data.local.BriefDao.BriefListItem;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefSourceEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.domain.editor.Brief;
import com.socialpilot.app.domain.editor.BriefForm;
import com.socialpilot.app.domain.editor.BriefFormValidator;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

public final class BriefRepository {
    public interface Completion { void complete(String briefId, boolean saved); }

    public interface SnapshotReader { void complete(BriefSnapshot snapshot); }

    private final BriefDao dao;
    private final ExecutorService io;

    public BriefRepository(BriefDao dao, ExecutorService io) {
        this.dao = dao;
        this.io = io;
    }

    public LiveData<List<BriefEntity>> observeRecent() { return dao.observeRecent(); }
    public LiveData<List<BriefListItem>> observeRecentDetails() {
        return dao.observeRecentDetails();
    }

    public void saveDraft(BriefForm form, List<Scope> scopes, Completion completion) {
        if (BriefFormValidator.validate(form, false).hasErrors())
            throw new IllegalArgumentException("Invalid brief draft");
        if (scopes == null || form.targets.size() != scopes.size())
            throw new IllegalArgumentException("Target scope mismatch");
        String briefId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        BriefEntity brief = new BriefEntity(briefId, null, form.topic, form.goal,
                form.audience, form.tone, form.contentLanguage, now, now);
        List<BriefSourceEntity> sources = new ArrayList<>();
        for (int index = 0; index < form.sources.size(); index++) {
            Brief.Source source = form.sources.get(index);
            sources.add(new BriefSourceEntity(UUID.randomUUID().toString(), briefId,
                    source.kind(), source.value(), index));
        }
        List<BriefTargetEntity> targets = new ArrayList<>();
        for (Brief.Target target : form.targets) {
            targets.add(new BriefTargetEntity(briefId, target.channelId(), target.platform()));
        }
        io.execute(() -> {
            try {
                dao.insertScoped(brief, sources, targets, scopes);
                completion.complete(briefId, true);
            } catch (RuntimeException error) {
                completion.complete(briefId, false);
            }
        });
    }

    public void readSnapshot(String briefId, SnapshotReader reader) {
        io.execute(() -> {
            BriefSnapshot snapshot;
            try {
                snapshot = dao.snapshot(briefId);
            } catch (RuntimeException failure) {
                snapshot = null;
            }
            reader.complete(snapshot);
        });
    }

    public void assignInitialTargets(String briefId, long expectedRevision, List<Scope> scopes,
            Completion completion) {
        List<BriefTargetEntity> targets = new ArrayList<>();
        for (Scope scope : scopes) {
            targets.add(new BriefTargetEntity(briefId, scope.channelId, scope.platform));
        }
        io.execute(() -> {
            try {
                dao.assignInitialTargets(briefId, expectedRevision, targets, scopes);
            } catch (RuntimeException failure) {
                completion.complete(briefId, false);
                return;
            }
            completion.complete(briefId, true);
        });
    }

    /** Reads one stable validated payload for a later AI admission; never reads live Views. */
    public Brief loadValidated(String briefId) {
        return validated(dao.snapshot(briefId));
    }

    public static Brief validated(BriefSnapshot snapshot) {
        if (snapshot == null) return null;
        BriefEntity row = snapshot.brief;
        List<Brief.Target> targets = new ArrayList<>();
        for (BriefTargetEntity target : snapshot.targets) {
            targets.add(new Brief.Target(target.channelId, target.platform));
        }
        List<Brief.Source> sources = new ArrayList<>();
        for (BriefSourceEntity source : snapshot.sources) {
            sources.add(new Brief.Source(source.kind, source.value));
        }
        return new Brief(row.briefId, row.topic, row.goal, row.audience, row.tone,
                row.contentLanguage, targets, sources);
    }
}
