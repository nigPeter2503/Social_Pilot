package com.socialpilot.app.ui.report;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.core.view.*;
import com.socialpilot.app.R;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.domain.report.*;
import java.text.*;
import java.util.*;

public final class WeeklyReportActivity extends AppCompatActivity {
    private WeeklyReportViewModel model;
    private Spinner channel, language;
    private EditText week, zone;
    private TextView result;
    private Button generate;
    private WeeklyReportEnvelope visibleReport;
    private Bundle pendingRestore;
    private String lastReportId, restoreReportId;
    private boolean restoring;
    private androidx.appcompat.app.AlertDialog activeDialog;
    private List<ChannelEntity> channels = Collections.emptyList();
    private LinearLayout root;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pendingRestore = saved == null ? null : saved.getBundle("report-ui-v1");
        ScrollView scroll = new ScrollView(this); root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int padding = (int)(16 * getResources().getDisplayMetrics().density); root.setPadding(padding,padding,padding,padding);
        scroll.addView(root); setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, insets) -> { var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            scroll.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets; });
        text(getString(R.string.report_title));
        text(getString(R.string.report_channel)); channel = new Spinner(this); root.addView(channel);
        text(getString(R.string.report_week)); week = input("yyyy-MM-dd", R.id.report_week_field);
        text(getString(R.string.report_zone)); zone = input("Asia/Ho_Chi_Minh", R.id.report_zone_field);
        zone.setText("Asia/Ho_Chi_Minh");
        week.setText(WeeklyReportDateDefaults.previousWeekMonday(System.currentTimeMillis(),"Asia/Ho_Chi_Minh"));
        language = new Spinner(this); language.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"VI","EN"}));
        language.setId(R.id.report_language_field); root.addView(language);
        generate = new Button(this); generate.setText(R.string.report_generate); root.addView(generate);
        Button cancel = new Button(this); cancel.setText(R.string.report_cancel); root.addView(cancel);
        Button history=new Button(this);history.setText(R.string.report_history);root.addView(history);
        Button sources=new Button(this);sources.setText(R.string.report_show_sources);root.addView(sources);
        sources.setOnClickListener(v->showSources());
        result = new TextView(this); result.setTextIsSelectable(true); root.addView(result);
        model = new ViewModelProvider(this).get(WeeklyReportViewModel.class);
        model.channels.observe(this, loaded -> { channels = loaded; List<String> names = new ArrayList<>();
            for (var c : loaded) names.add(c.displayName == null ? c.platform : c.displayName);
            if (names.isEmpty()) names.add(getString(R.string.report_no_channel));
            channel.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names)); channel.post(this::restoreIfReady); });
        model.state.observe(this,this::render);
        history.setOnClickListener(v->{if(select())model.loadHistory();});
        model.history.observe(this,loaded->{
            if(loaded==null)return;
            if(!loaded.available()){restoreReportId=null;lastReportId=null;result.setText(R.string.report_history_unavailable);return;}
            if(loaded.reports().isEmpty()){restoreReportId=null;lastReportId=null;result.setText(R.string.report_history_empty);return;}
            var historySelection=model.controller.state().selection();
            if(restoreReportId!=null){
                String expected=restoreReportId;restoreReportId=null;
                for(var report:loaded.reports())if(expected.equals(report.source.query.reportId)&&matches(report,historySelection)){
                    render(new WeeklyReportController.State(WeeklyReportController.Status.READY,historySelection,report,null));return;
                }
                lastReportId=null;result.setText(R.string.report_history_unavailable);return;
            }
            String[] names=loaded.reports().stream().map(report->report.source.query.language+" · "+report.source.query.start).toArray(String[]::new);
            activeDialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.report_history).setItems(names,(dialog,index)->{
                if(!getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                    ||loaded!=model.history.getValue()||historySelection==null||!historySelection.equals(model.controller.state().selection()))return;
                var report=loaded.reports().get(index);
                if(!historySelection.channelId().equals(report.source.query.channelId)||historySelection.revision()!=report.source.query.revision)return;
                render(new WeeklyReportController.State(WeeklyReportController.Status.READY,historySelection,report,null));
            }).create();activeDialog.show();
        });
        generate.setOnClickListener(v -> start()); cancel.setOnClickListener(v -> {clearRestoration();model.cancel();});
        AdapterView.OnItemSelectedListener changed = new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) { if(!restoring&&pendingRestore==null&&model.controller.state().selection()!=null){clearRestoration();model.cancel();} }
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if(restoring||pendingRestore!=null)return;
                var selected=model.controller.state().selection();if(selected==null)return;int index=channel.getSelectedItemPosition();
                if(selected!=null&&index>=0&&index<channels.size()){
                    var c=channels.get(index);String lang=language.getSelectedItemPosition()==0?"vi":"en";
                    if(selected.channelId().equals(c.channelId)&&selected.revision()==c.connectionRevision&&selected.language().equals(lang))return;
                }
                clearRestoration();model.cancel();
            }
        };
        channel.setOnItemSelectedListener(changed); language.setOnItemSelectedListener(changed);
        android.text.TextWatcher edits = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { if(!restoring&&pendingRestore==null&&model.controller.state().selection()!=null){clearRestoration();model.cancel();} }
            public void afterTextChanged(android.text.Editable s) {}
        };
        week.addTextChangedListener(edits); zone.addTextChangedListener(edits);
    }
    private EditText input(String hint,int id) { EditText input = new EditText(this); input.setId(id); input.setHint(hint); input.setSingleLine(true); root.addView(input); return input; }
    private void text(String value) { TextView label = new TextView(this); label.setText(value); root.addView(label); }
    private void start() { if(select())model.controller.generate(); }
    private boolean select() {
        int index = channel.getSelectedItemPosition();
        if(index < 0 || index >= channels.size()) { result.setText(R.string.report_no_channel); return false; }
        try {
            String zoneId = zone.getText().toString().trim();
            if(!Arrays.asList(TimeZone.getAvailableIDs()).contains(zoneId)) throw new IllegalArgumentException("zone");
            String day = week.getText().toString().trim();
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT); format.setLenient(false); format.setTimeZone(TimeZone.getTimeZone(zoneId));
            Date parsed = format.parse(day); if(parsed == null || !format.format(parsed).equals(day)) throw new IllegalArgumentException("date");
            var c = channels.get(index);
            model.controller.select(new WeeklyReportController.Selection(c.channelId,c.connectionRevision,parsed.getTime(),zoneId,language.getSelectedItemPosition()==0?"vi":"en"));
            return true;
        } catch (IllegalArgumentException | ParseException invalid) { result.setText(R.string.report_invalid_week); return false; }
    }
    private void render(WeeklyReportController.State state) {
        if(state.status()!=WeeklyReportController.Status.READY&&activeDialog!=null)activeDialog.dismiss();
        visibleReport=state.report();
        if(visibleReport!=null)lastReportId=visibleReport.source.query.reportId;
        generate.setEnabled(state.status()!=WeeklyReportController.Status.LOADING);
        if(state.status()==WeeklyReportController.Status.READY) {
            var query=state.report().source.query;
            android.content.Context wording=reportWording(query.language);
            java.text.DateFormat dates=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.DEFAULT,java.text.DateFormat.DEFAULT,Locale.forLanguageTag(query.language));dates.setTimeZone(TimeZone.getTimeZone(query.zone));
            StringBuilder output = new StringBuilder(wording.getString(R.string.report_period,dates.format(new Date(query.start)),dates.format(new Date(query.end)),query.zone)).append("\n\n"); var view = WeeklyReportPresentation.from(state.report());
            for(var c:view.claims) output.append(c.definition()).append(": ").append(c.value()==null?wording.getString(R.string.report_missing):c.value()+" "+c.unit())
                .append("\n").append(wording.getString(c.reason().equals("NONE")?R.string.report_verified:R.string.report_missing)).append("\n")
                .append(wording.getString(R.string.report_sources,String.join("\n",c.sources()))).append("\n\n");
            for(var section:view.sections) output.append(wording.getString(sectionText(section.code()),section.rowId())).append("\n");
            result.setText(output.toString()); return;
        }
        int message = switch(state.status()) { case LOADING -> R.string.report_loading; case CANCELLED -> R.string.report_cancelled;
            case UNAVAILABLE -> R.string.report_source_unavailable; case ERROR -> R.string.report_failed; default -> R.string.report_select; };
        if(state.reason()!=null)message=errorText(state.reason(),message);
        result.setText(message);
    }
    private int errorText(String reason,int fallback){return switch(reason){
        case "PERMISSION_REQUIRED" -> R.string.report_permission;
        case "BUDGET_LIMIT_REACHED","BUDGET_STOPPED" -> R.string.report_budget;
        case "NO_MODEL_SELECTED","MODEL_BLOCKED","PROVIDER_NOT_REGISTERED","KEY_NOT_USABLE","KEY_UNAVAILABLE" -> R.string.report_model;
        case "INVALID_REPORT" -> R.string.report_invalid_output;
        case "STALE_CONTEXT" -> R.string.report_changed;
        case "REQUEST_ALREADY_EXISTS" -> R.string.report_duplicate;
        case "STORAGE_UNAVAILABLE" -> R.string.report_storage_unavailable;
        default -> fallback;
    };}
    private android.content.Context reportWording(String language){
        var configuration=new android.content.res.Configuration(getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));return createConfigurationContext(configuration);
    }
    private void showSources(){
        if(visibleReport==null)return;var source=visibleReport.source;
        String[] titles=source.included.stream().map(sample->sample.definition+" · "+sample.id.substring(0,Math.min(8,sample.id.length()))).toArray(String[]::new);
        activeDialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.report_show_sources).setItems(titles,(dialog,index)->{
            var sample=source.included.get(index);var identity=sample.identity;
            java.text.DateFormat dates=java.text.DateFormat.getDateTimeInstance();dates.setTimeZone(TimeZone.getTimeZone(source.query.zone));
            String detail=getString(R.string.report_source_detail,identity.snapshotId(),identity.collectionId(),sample.definition,sample.version,sample.unit,dates.format(new Date(sample.eventAt)),dates.format(new Date(sample.collectedAt)));
            activeDialog=new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.report_show_sources).setMessage(detail).setPositiveButton(android.R.string.ok,null).create();activeDialog.show();
        }).create();activeDialog.show();
    }
    private int sectionText(String code) { return switch(code) { case "OBSERVATION" -> R.string.report_observation;
        case "INSUFFICIENT_DATA" -> R.string.report_insufficient; case "CONTENT_MAY_CONTRIBUTE" -> R.string.report_hypothesis;
        case "COLLECT_MORE" -> R.string.report_collect; default -> R.string.report_review; }; }
    private void clearRestoration(){pendingRestore=null;restoreReportId=null;lastReportId=null;}
    private boolean matches(WeeklyReportEnvelope report,WeeklyReportController.Selection selected){
        if(selected==null)return false;var q=report.source.query;
        // History may intentionally show a different period/language than the generation form.
        return selected.channelId().equals(q.channelId)&&selected.revision()==q.revision;
    }
    private void restoreIfReady(){
        if(pendingRestore==null||channels.isEmpty()||!getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))return;
        Bundle saved=pendingRestore;pendingRestore=null;restoring=true;
        try{
            int chosen=-1;for(int i=0;i<channels.size();i++)if(channels.get(i).channelId.equals(saved.getString("channel"))&&channels.get(i).connectionRevision==saved.getLong("revision")){chosen=i;break;}
            if(chosen<0){lastReportId=null;result.setText(R.string.report_changed);return;}
            channel.setSelection(chosen);week.setText(saved.getString("week",""));zone.setText(saved.getString("zone",""));language.setSelection("en".equals(saved.getString("language"))?1:0);
            if(select()){restoreReportId=saved.getString("reportId");if(restoreReportId!=null)model.loadHistory();}
        }finally{restoring=false;}
    }
    @Override protected void onStart(){super.onStart();channel.post(this::restoreIfReady);}

    private Bundle captureUiState(){
        if(pendingRestore!=null)return new Bundle(pendingRestore);
        int index=channel.getSelectedItemPosition();
        if(index<0||index>=channels.size())return null;
        var c=channels.get(index);Bundle state=new Bundle();state.putString("channel",c.channelId);state.putLong("revision",c.connectionRevision);
        state.putString("week",week.getText().toString());state.putString("zone",zone.getText().toString());state.putString("language",language.getSelectedItemPosition()==0?"vi":"en");state.putString("reportId",lastReportId);return state;
    }
    @Override protected void onSaveInstanceState(Bundle out){
        Bundle state=captureUiState();if(state!=null)out.putBundle("report-ui-v1",state);super.onSaveInstanceState(out);
    }
    @Override protected void onStop() {
        // A displayed history report is reloaded through current authority on return, just as after process death.
        if(visibleReport!=null)pendingRestore=captureUiState();
        if(model.controller.state().selection()!=null)model.cancel();
        super.onStop();
    }
}
