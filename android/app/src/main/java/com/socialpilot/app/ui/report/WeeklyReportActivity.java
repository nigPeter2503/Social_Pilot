package com.socialpilot.app.ui.report;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.databinding.ActivityWeeklyReportBinding;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.ui.PrototypeChrome;
import com.socialpilot.app.ui.UiKit;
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
    private ActivityWeeklyReportBinding binding;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pendingRestore = saved == null ? null : saved.getBundle("report-ui-v1");
        binding = ActivityWeeklyReportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        binding.header.headerTitle.setText(R.string.report_title);
        channel = binding.reportChannel;
        week = binding.reportWeekField; zone = binding.reportZoneField;
        week.setSaveEnabled(false); zone.setSaveEnabled(false);
        zone.setText("Asia/Ho_Chi_Minh");
        week.setText(WeeklyReportDateDefaults.previousWeekMonday(System.currentTimeMillis(),"Asia/Ho_Chi_Minh"));
        binding.reportWeekLayout.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_CUSTOM);
        binding.reportWeekLayout.setEndIconDrawable(R.drawable.sp_calendar);
        binding.reportWeekLayout.setEndIconContentDescription(R.string.report_week_pick);
        binding.reportWeekLayout.setEndIconOnClickListener(v -> pickWeek());
        language = binding.reportLanguageField;
        language.setAdapter(options(Arrays.asList(getString(R.string.report_lang_vi),getString(R.string.report_lang_en))));
        generate = binding.reportGenerate;
        Button cancel = binding.reportCancel, history = binding.reportHistory;
        binding.reportSources.setOnClickListener(v->showSources());
        result = binding.reportMessage;
        binding.header.headerBack.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        binding.reportAgain.setOnClickListener(v -> showForm());
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (binding.reportResult.getVisibility() == View.VISIBLE) showForm(); else finish();
            }
        });
        say(R.string.report_select);
        describeWeek();
        model = new ViewModelProvider(this).get(WeeklyReportViewModel.class);
        model.channels.observe(this, loaded -> { channels = loaded; List<String> names = new ArrayList<>();
            for (var c : loaded) names.add(c.displayName == null ? c.platform : c.displayName);
            if (names.isEmpty()) names.add(getString(R.string.report_no_channel));
            channel.setAdapter(options(names)); channel.post(this::restoreIfReady); });
        model.state.observe(this,this::render);
        history.setOnClickListener(v->{if(select())model.loadHistory();});
        model.history.observe(this,loaded->{
            if(loaded==null)return;
            if(!loaded.available()){restoreReportId=null;lastReportId=null;say(R.string.report_history_unavailable);return;}
            if(loaded.reports().isEmpty()){restoreReportId=null;lastReportId=null;say(R.string.report_history_empty);return;}
            var historySelection=model.controller.state().selection();
            if(restoreReportId!=null){
                String expected=restoreReportId;restoreReportId=null;
                for(var report:loaded.reports())if(expected.equals(report.source.query.reportId)&&matches(report,historySelection)){
                    render(new WeeklyReportController.State(WeeklyReportController.Status.READY,historySelection,report,null));return;
                }
                lastReportId=null;say(R.string.report_history_unavailable);return;
            }
            String[] names=loaded.reports().stream().map(report->getString(R.string.report_history_item,day(report.source.query.start,report.source.query.zone),
                    getString("en".equals(report.source.query.language)?R.string.report_lang_en:R.string.report_lang_vi))).toArray(String[]::new);
            activeDialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.report_history).setItems(names,(dialog,index)->{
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
            public void afterTextChanged(android.text.Editable s) { describeWeek(); }
        };
        week.addTextChangedListener(edits); zone.addTextChangedListener(edits);
    }
    private ArrayAdapter<String> options(List<String> values) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.item_select, values);
        adapter.setDropDownViewResource(R.layout.item_select_option);
        return adapter;
    }
    private void say(int message) {
        boolean attention = message != R.string.report_select && message != R.string.report_loading
                && message != R.string.report_cancelled && message != R.string.report_history_empty;
        UiKit.setMessage(result, attention ? UiKit.Tone.WARN : UiKit.Tone.INFO, getString(message));
        result.setVisibility(View.VISIBLE);
        showForm();
    }
    private void showForm() {
        binding.reportForm.setVisibility(View.VISIBLE);
        binding.reportResult.setVisibility(View.GONE);
        binding.reportGenerate.setVisibility(View.VISIBLE);
        binding.reportAgain.setVisibility(View.GONE);
        // A report that is no longer on screen must not linger in the hidden result block.
        binding.reportCards.removeAllViews();
        binding.reportHeadline.setText("");
        binding.reportPeriod.setText("");
    }
    /** Reads the typed Monday back as a full week, or clears the hint while the date is incomplete. */
    private void describeWeek() {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT); format.setLenient(false);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            String typed = week.getText().toString().trim();
            Date monday = format.parse(typed);
            if (monday == null || !format.format(monday).equals(typed)) throw new ParseException(typed, 0);
            SimpleDateFormat words = new SimpleDateFormat("EEEE dd/MM", getResources().getConfiguration().locale);
            words.setTimeZone(TimeZone.getTimeZone("UTC"));
            String text = getString(R.string.report_week_help, words.format(monday),
                    words.format(new Date(monday.getTime() + 6 * 24 * 60 * 60 * 1000L)));
            binding.reportWeekLayout.setHelperText(text);
        } catch (ParseException incomplete) {
            binding.reportWeekLayout.setHelperText(getString(R.string.report_week_hint));
        }
    }
    private void pickWeek() {
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.report_week_pick).build();
        picker.addOnPositiveButtonClickListener(chosen -> {
            Calendar day = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.ROOT);
            day.setTimeInMillis(chosen);
            day.add(Calendar.DAY_OF_YEAR, -((day.get(Calendar.DAY_OF_WEEK) + 5) % 7));
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            week.setText(format.format(day.getTime()));
        });
        picker.show(getSupportFragmentManager(), "report-week");
    }
    private String day(long value, String zoneId) {
        SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone(zoneId));
        return format.format(new Date(value));
    }
    private static String metric(android.content.Context wording, String definition) {
        int id = wording.getResources().getIdentifier("analytics_metric_" + definition.toLowerCase(Locale.ROOT),
                "string", wording.getPackageName());
        return id == 0 ? definition : wording.getString(id).toLowerCase(wording.getResources().getConfiguration().locale);
    }
    private void start() { if(select())model.controller.generate(); }
    private boolean select() {
        int index = channel.getSelectedItemPosition();
        if(index < 0 || index >= channels.size()) { say(R.string.report_no_channel); return false; }
        try {
            String zoneId = zone.getText().toString().trim();
            if(!Arrays.asList(TimeZone.getAvailableIDs()).contains(zoneId)) throw new IllegalArgumentException("zone");
            String day = week.getText().toString().trim();
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT); format.setLenient(false); format.setTimeZone(TimeZone.getTimeZone(zoneId));
            Date parsed = format.parse(day); if(parsed == null || !format.format(parsed).equals(day)) throw new IllegalArgumentException("date");
            var c = channels.get(index);
            model.controller.select(new WeeklyReportController.Selection(c.channelId,c.connectionRevision,parsed.getTime(),zoneId,language.getSelectedItemPosition()==0?"vi":"en"));
            return true;
        } catch (IllegalArgumentException | ParseException invalid) { say(R.string.report_invalid_week); return false; }
    }
    private void render(WeeklyReportController.State state) {
        if(state.status()!=WeeklyReportController.Status.READY&&activeDialog!=null)activeDialog.dismiss();
        visibleReport=state.report();
        if(visibleReport!=null)lastReportId=visibleReport.source.query.reportId;
        generate.setEnabled(state.status()!=WeeklyReportController.Status.LOADING);
        binding.reportCancel.setVisibility(state.status()==WeeklyReportController.Status.LOADING?View.VISIBLE:View.GONE);
        if(state.status()==WeeklyReportController.Status.READY) {
            var query=state.report().source.query;
            android.content.Context wording=reportWording(query.language);
            binding.reportPeriod.setText(wording.getString(R.string.report_period, day(query.start, query.zone), day(query.end - 1, query.zone)));
            binding.reportCards.removeAllViews();
            var view = WeeklyReportPresentation.from(state.report());
            Map<String,String> facts = new HashMap<>();
            String headline = null; boolean verified = true;
            for (var claim : view.claims) {
                String name = metric(wording, claim.definition());
                String fact = claim.value() == null ? name : wording.getString(R.string.report_metric,
                        claim.value() + ("PERCENT".equals(claim.unit()) ? "%" : ""), name);
                facts.put(claim.id(), fact);
                verified &= "NONE".equals(claim.reason());
                if (headline == null && claim.value() != null) headline = fact;
            }
            binding.reportHeadline.setText(headline == null ? wording.getString(R.string.report_missing) : headline);
            UiKit.setBadge(binding.reportBadge, verified ? UiKit.Tone.OK : UiKit.Tone.WARN,
                    verified ? R.drawable.sp_check : R.drawable.sp_warn,
                    wording.getString(verified ? R.string.report_verified : R.string.report_missing));
            if (view.claims.size() > 1) {
                LinearLayout all = UiKit.card(binding.reportCards);
                for (var claim : view.claims) UiKit.text(all, R.style.TextAppearance_SocialPilot_Body, claim.value() == null
                        ? wording.getString(R.string.report_insufficient, facts.get(claim.id())) : facts.get(claim.id()));
            }
            LinearLayout card = null; String kind = null;
            for (var section : view.sections) {
                if (card == null || !section.kind().equals(kind)) {
                    kind = section.kind(); card = UiKit.card(binding.reportCards);
                    UiKit.text(card, R.style.TextAppearance_SocialPilot_Section, wording.getString(switch (kind) {
                        case "interpretations" -> R.string.report_heading_interpretations;
                        case "hypotheses" -> R.string.report_heading_hypotheses;
                        default -> R.string.report_heading_actions; }));
                }
                UiKit.text(card, R.style.TextAppearance_SocialPilot_Body,
                        wording.getString(sectionText(section.code()), facts.getOrDefault(section.rowId(), section.rowId())));
            }
            result.setText(""); result.setVisibility(View.GONE);
            binding.reportForm.setVisibility(View.GONE); binding.reportResult.setVisibility(View.VISIBLE);
            binding.reportGenerate.setVisibility(View.GONE); binding.reportAgain.setVisibility(View.VISIBLE);
            return;
        }
        int message = switch(state.status()) { case LOADING -> R.string.report_loading; case CANCELLED -> R.string.report_cancelled;
            case UNAVAILABLE -> R.string.report_source_unavailable; case ERROR -> R.string.report_failed; default -> R.string.report_select; };
        if(state.reason()!=null)message=errorText(state.reason(),message);
        say(message);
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
        String[] titles=source.included.stream().map(sample->metric(this,sample.definition)+", "+day(sample.eventAt,source.query.zone)).toArray(String[]::new);
        activeDialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.report_show_sources).setItems(titles,(dialog,index)->{
            var sample=source.included.get(index);var identity=sample.identity;
            java.text.DateFormat dates=java.text.DateFormat.getDateTimeInstance();dates.setTimeZone(TimeZone.getTimeZone(source.query.zone));
            String detail=getString(R.string.report_source_detail,identity.snapshotId(),identity.collectionId(),metric(this,sample.definition),sample.version,sample.unit,dates.format(new Date(sample.eventAt)),dates.format(new Date(sample.collectedAt)));
            activeDialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.report_show_sources).setMessage(detail).setPositiveButton(R.string.sp_close,null).create();activeDialog.show();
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
            if(chosen<0){lastReportId=null;say(R.string.report_changed);return;}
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
