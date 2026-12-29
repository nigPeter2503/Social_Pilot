package com.socialpilot.app.data.ai;

import com.google.gson.Gson;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import java.io.*;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.CRC32;

/** Append-only campaign accounting, additional to the shared AttemptLedger. Never stores prompts/keys/text.
 * Local file ownership/backup integrity is an operator responsibility; this is not tamper-proof storage. */
public final class EvaluationRunJournal {
    public record Caps(long perRequest, long perRun, long daily, long total, int maxAttempts) {
        public static final Caps APPROVED = new Caps(10_000, 300_000, 500_000, 750_000, 100);
        public Caps {
            if(perRequest<=0||perRequest>10_000||perRun<=0||perRun>300_000||daily<=0||daily>500_000
                    ||total<=0||total>750_000||maxAttempts<1||maxAttempts>100)
                throw new IllegalArgumentException("Evaluation caps exceed approval or are missing");
        }
    }
    public record Entry(String id, String permitKey, String permitId, String runId, String sampleId, AiTaskType task,
            String sourceSha,String projectAlias,String model,String priceRevision,
            String day, long reservedMicros, long chargedMicros, String state, String requestId, AiUsage usage) {}
    public record Snapshot(String campaignId, List<Entry> entries, String stopped) {}
    private static final int MAGIC=0x4556414c, MAX_FRAME=1_048_576, MAX_FILE=16_777_216;
    private static final Gson JSON=new Gson();
    private static final ConcurrentHashMap<String,Object> LOCKS=new ConcurrentHashMap<>();
    private final File file;
    private static final class State {
        int version=1;
        String campaignId, stopped;
        Caps caps;
        long lastMillis;
        List<Entry> entries=new ArrayList<>();
    }
    private interface Work<T> { T apply(State state) throws IOException; }
    public EvaluationRunJournal(File file) { this.file=Objects.requireNonNull(file); }

    /** Explicit first provisioning only. Open/recovery never creates or resets a missing journal. */
    public static EvaluationRunJournal initialize(File target, String campaignId, Caps caps) throws IOException {
        EvaluationRunner.identifier(campaignId);Objects.requireNonNull(caps);
        File file=target.getCanonicalFile();
        synchronized(LOCKS.computeIfAbsent(file.getPath(),ignored->new Object())){
            if(!file.createNewFile())throw new IOException("Campaign journal already exists");
            State state=new State();state.campaignId=campaignId;state.caps=caps;
            try(var data=new RandomAccessFile(file,"rw")){append(data,state);}
        }
        return new EvaluationRunJournal(file);
    }
    public Snapshot snapshot() throws IOException {
        return transaction(false,s->new Snapshot(s.campaignId,List.copyOf(s.entries),s.stopped));
    }
    String reserve(EvaluationRunner.Permit permit,String sampleId,AiTaskType task,long bound,long now) throws IOException {
        String result=transaction(true,s->{
            if(!s.campaignId.equals(permit.campaignId()))throw new IllegalStateException("Wrong campaign");
            if(now<s.lastMillis){s.stopped="CLOCK_BACKWARD";return null;}
            s.lastMillis=now;
            if(s.stopped!=null)return null;
            if(s.entries.stream().anyMatch(e->e.state().equals("PENDING")||e.state().equals("UNCERTAIN")))return null;
            if(s.entries.stream().anyMatch(e->e.permitId().equals(permit.permitId())&&(
                    !e.permitKey().equals(permit.key())||e.sampleId().equals(sampleId))))return null;
            if(bound<0||bound>s.caps.perRequest()||s.entries.size()>=s.caps.maxAttempts()
                    ||s.entries.stream().filter(e->e.permitId().equals(permit.permitId())).count()>=permit.maxAttempts())return null;
            String day=Instant.ofEpochMilli(now).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate().toString();
            long run=0,daily=0,total=0;
            for(Entry row:s.entries){
                total=Math.addExact(total,row.chargedMicros());
                if(row.runId().equals(permit.runId()))run=Math.addExact(run,row.chargedMicros());
                if(row.day().equals(day))daily=Math.addExact(daily,row.chargedMicros());
            }
            if(bound>s.caps.perRun()-run||bound>s.caps.daily()-daily||bound>s.caps.total()-total)return null;
            String id=UUID.randomUUID().toString();
            s.entries.add(new Entry(id,permit.key(),permit.permitId(),permit.runId(),sampleId,task,
                    permit.sourceSha(),permit.projectAlias(),permit.model(),permit.priceRevision(),day,
                    bound,bound,"PENDING",null,null));
            return id;
        });
        if(result==null)throw new IllegalStateException("Evaluation admission closed");
        return result;
    }
    /** Only the runner supplies terminal facts from the authoritative shared gateway/ledger. */
    void complete(String ticket,String requestId,Long actual,AiUsage usage,boolean undispatched,
            String stop,long now) throws IOException {
        transaction(true,s->{
            for(int i=0;i<s.entries.size();i++){
                Entry old=s.entries.get(i);if(!old.id().equals(ticket))continue;
                if(!old.state().equals("PENDING"))return null;
                if(actual!=null&&actual<0)throw new IllegalArgumentException("Negative actual cost");
                long charge=undispatched?0:actual==null?old.reservedMicros():actual;
                String status=undispatched?"RELEASED":actual==null?"UNCERTAIN":"SETTLED";
                if(now<s.lastMillis&&s.stopped==null)s.stopped="CLOCK_BACKWARD";
                s.lastMillis=Math.max(now,s.lastMillis);
                if(status.equals("UNCERTAIN")&&s.stopped==null)s.stopped="UNCERTAIN";
                if(actual!=null&&actual>old.reservedMicros()&&s.stopped==null)s.stopped="ACTUAL_EXCEEDS_RESERVATION";
                if(stop!=null&&s.stopped==null)s.stopped=stop;
                s.entries.set(i,new Entry(old.id(),old.permitKey(),old.permitId(),old.runId(),old.sampleId(),old.task(),
                        old.sourceSha(),old.projectAlias(),old.model(),old.priceRevision(),old.day(),old.reservedMicros(),charge,status,requestId,usage));
                return null;
            }
            throw new IllegalStateException("Unknown evaluation ticket");
        });
    }
    private <T>T transaction(boolean write,Work<T> work) throws IOException {
        File target=file.getCanonicalFile();
        synchronized(LOCKS.computeIfAbsent(target.getPath(),ignored->new Object())){
            if(!target.isFile())throw new IOException("Campaign journal missing");
            try(var lockFile=new RandomAccessFile(target.getPath()+".lock","rw");
                    FileLock lock=lockFile.getChannel().lock();var data=new RandomAccessFile(target,"rw")){
                State state=read(data);T result=work.apply(state);if(write)append(data,state);return result;
            }
        }
    }
    private static State read(RandomAccessFile data) throws IOException {
        if(data.length()==0||data.length()>MAX_FILE)throw new IOException("Campaign journal unavailable");
        State latest=null;
        try{
            while(data.getFilePointer()<data.length()){
                if(data.readInt()!=MAGIC)throw new IOException("Invalid journal frame");
                int size=data.readInt();if(size<1||size>MAX_FRAME)throw new IOException("Invalid frame size");
                byte[] bytes=new byte[size];data.readFully(bytes);long expected=data.readLong();
                CRC32 crc=new CRC32();crc.update(bytes);if(crc.getValue()!=expected)throw new IOException("Damaged journal frame");
                State next=JSON.fromJson(new String(bytes,StandardCharsets.UTF_8),State.class);validate(next);
                if(latest!=null&&(!latest.campaignId.equals(next.campaignId)||!latest.caps.equals(next.caps)
                        ||next.entries.size()<latest.entries.size()||next.lastMillis<latest.lastMillis))
                    throw new IOException("Journal continuity changed");
                latest=next;
            }
        }catch(RuntimeException invalid){throw new IOException("Invalid campaign journal",invalid);}
        if(latest==null)throw new IOException("Empty campaign journal");return latest;
    }
    private static void validate(State state) throws IOException {
        if(state==null||state.version!=1||state.campaignId==null||state.caps==null||state.entries==null
                ||state.entries.size()>state.caps.maxAttempts())throw new IOException("Invalid campaign state");
        EvaluationRunner.identifier(state.campaignId);
        var ids=new HashSet<String>();var samples=new HashSet<String>();
        for(Entry row:state.entries){
            if(row==null||row.id()==null||row.permitKey()==null||row.task()==null||row.day()==null
                    ||row.permitId()==null||row.runId()==null||row.sampleId()==null||row.sourceSha()==null
                    ||row.projectAlias()==null||row.model()==null||row.priceRevision()==null||row.reservedMicros()<0
                    ||row.reservedMicros()>state.caps.perRequest()||row.chargedMicros()<0
                    ||!Set.of("PENDING","SETTLED","RELEASED","UNCERTAIN").contains(row.state())
                    ||!ids.add(row.id())||!samples.add(row.permitId()+"/"+row.sampleId()))throw new IOException("Invalid campaign entry");
            if(row.state().equals("RELEASED")&&row.chargedMicros()!=0)throw new IOException("Invalid released charge");
            if((row.state().equals("PENDING")||row.state().equals("UNCERTAIN"))
                    &&row.chargedMicros()!=row.reservedMicros())throw new IOException("Invalid held charge");
        }
    }
    private static void append(RandomAccessFile data,State state) throws IOException {
        validate(state);byte[] bytes=JSON.toJson(state).getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_FRAME||data.length()+bytes.length+16>MAX_FILE)throw new IOException("Journal capacity reached");
        CRC32 crc=new CRC32();crc.update(bytes);data.seek(data.length());
        data.writeInt(MAGIC);data.writeInt(bytes.length);data.write(bytes);data.writeLong(crc.getValue());data.getFD().sync();
    }
}
