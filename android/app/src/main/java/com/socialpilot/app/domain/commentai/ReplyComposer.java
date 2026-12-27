package com.socialpilot.app.domain.commentai;

import java.util.Objects;

/** A screen session, never a durable claim. Authority may be absent while the user edits a draft. */
public final class ReplyComposer implements AutoCloseable {
    public enum Status { EDITING, GENERATING, SUGGESTED, APPROVED, BLOCKED, CANCELLED, STALE }
    public record State(String selectionKey, String text, Status status, String reason, boolean canSuggest, boolean canApprove) {}
    public interface Callback { void complete(CommentResponse response, String error); }
    public interface Suggestions { void start(CommentContext context, Callback callback); void cancel(); }
    public interface Approval { boolean save(CommentContext context, String exactText); }
    public interface Observer { void changed(State state); }
    private final Suggestions suggestions;
    private final Approval approvals;
    private final Observer observer;
    private State state = new State(null,"",Status.EDITING,null,false,false);
    private CommentContext context;
    private ManualReplyDraft draft;
    private long generation;
    private boolean closed;
    public ReplyComposer(Suggestions suggestions, Approval approvals, Observer observer) {
        this.suggestions = Objects.requireNonNull(suggestions); this.approvals = Objects.requireNonNull(approvals);
        this.observer = Objects.requireNonNull(observer);
    }
    public State state() { return state; }
    public void select(String key, CommentContext authoritativeContext) {
        requireOpen();
        if(key==null||key.trim().isEmpty())throw new IllegalArgumentException("selection");
        String retained = key.equals(state.selectionKey()) ? state.text() : "";
        generation++; suggestions.cancel(); context = authoritativeContext;
        draft = context == null ? null : new ManualReplyDraft(context);
        if(draft != null) draft.edit(retained);
        publish(key, retained, Status.EDITING, context==null?"CONTEXT_UNAVAILABLE":null);
    }
    public void edit(String text) {
        requireOpen(); if(state.selectionKey()==null)throw new IllegalStateException("selection");
        generation++; suggestions.cancel();
        if(draft!=null) draft.edit(text);
        publish(state.selectionKey(),Objects.requireNonNull(text),Status.EDITING,context==null?"CONTEXT_UNAVAILABLE":null);
    }
    public void suggest() {
        requireOpen();
        if(context==null) { publish(state.selectionKey(),state.text(),Status.BLOCKED,"CONTEXT_UNAVAILABLE"); return; }
        long operation=++generation; suggestions.cancel(); long draftGeneration=draft.generate();
        String key=context.key(); publish(state.selectionKey(),state.text(),Status.GENERATING,null);
        try { suggestions.start(context,(response,error)-> {
            if(closed||operation!=generation)return;
            if(response==null||error!=null||response.suggestion==null) {
                draft.cancel(); publish(state.selectionKey(),state.text(),Status.BLOCKED,error==null?"INVALID_SUGGESTION":error); return;
            }
            if(draft.suggest(draftGeneration,key,response.suggestion))publish(state.selectionKey(),draft.text(),Status.SUGGESTED,null);
        }); } catch(RuntimeException unavailable) { if(operation==generation)publish(state.selectionKey(),state.text(),Status.BLOCKED,"SUGGESTION_UNAVAILABLE"); }
    }
    /** Approval port must recheck authority and durably store exact bytes. No network send occurs here. */
    public void approve(String confirmedText) {
        requireOpen();
        if(context==null||context.parent==CommentContext.Parent.UNKNOWN||draft==null||state.status()==Status.STALE||!state.text().equals(confirmedText)||confirmedText.trim().isEmpty()) {
            publish(state.selectionKey(),state.text(),Status.BLOCKED,"APPROVAL_UNAVAILABLE"); return;
        }
        generation++; suggestions.cancel();
        try {
            draft.approve(confirmedText);
            if(!approvals.save(context,confirmedText)) { draft.cancel(); publish(state.selectionKey(),state.text(),Status.BLOCKED,"APPROVAL_UNAVAILABLE"); return; }
            publish(state.selectionKey(),confirmedText,Status.APPROVED,null);
        } catch(RuntimeException failure) { draft.cancel(); publish(state.selectionKey(),state.text(),Status.BLOCKED,"APPROVAL_UNAVAILABLE"); }
    }
    public void cancel() {
        if(closed)return; generation++; suggestions.cancel(); if(draft!=null)draft.cancel();
        publish(state.selectionKey(),state.text(),Status.CANCELLED,context==null?"CONTEXT_UNAVAILABLE":null);
    }
    public void invalidate() {
        if(closed)return; generation++; suggestions.cancel(); if(draft!=null)draft.invalidate(); context=null; draft=null;
        publish(state.selectionKey(),state.text(),Status.STALE,"STALE_CONTEXT");
    }
    private void publish(String key,String text,Status status,String reason) {
        boolean current=context!=null&&status!=Status.STALE;
        state=new State(key,text,status,reason,current&&status!=Status.GENERATING,current&&context.parent!=CommentContext.Parent.UNKNOWN&&!text.trim().isEmpty()&&status!=Status.GENERATING);
        observer.changed(state);
    }
    private void requireOpen(){if(closed)throw new IllegalStateException("closed");}
    @Override public void close(){if(!closed){generation++;closed=true;suggestions.cancel();context=null;draft=null;}}
}
