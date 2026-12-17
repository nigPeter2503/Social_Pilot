package com.socialpilot.app.domain.report;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class WeeklyReportDuplicateFieldsTest {
    private final WeeklySource source=WeeklyReportTest.fixture("vi",false);
    private final String valid=WeeklyReportTest.output(source);
    private String duplicate(JsonObject target,String field,String encodedName,String value,boolean before) {
        String original=target.toString(),entry="\""+encodedName+"\":"+value;
        String changed=before?"{"+entry+","+original.substring(1):original.substring(0,original.length()-1)+","+entry+"}";
        return valid.replace(original,changed);
    }
    private void reject(JsonObject target,String field,String alternate) {
        for(boolean before:new boolean[]{true,false})for(String value:List.of(target.get(field).toString(),alternate)) {
            String input=duplicate(target,field,field,value,before);
            assertThrows(field+" before="+before,IllegalArgumentException.class,()->WeeklyReportValidator.validate(input,source));
        }
    }
    @Test public void duplicateDecodedNamesAtRootAndEveryStructuredObjectAreRejected() {
        JsonObject root=JsonParser.parseString(valid).getAsJsonObject();
        reject(root,"language","\"en\"");reject(root,"sourceKey","\"different\"");
        for(JsonElement element:root.getAsJsonArray("claims")) {
            JsonObject claim=element.getAsJsonObject();
            for(String field:claim.keySet())reject(claim,field,field.equals("sourceIds")?"[]":field.equals("value")?"999":"null");
        }
        for(String section:List.of("interpretations","actions"))for(JsonElement element:root.getAsJsonArray(section)) {
            JsonObject item=element.getAsJsonObject();reject(item,"code","\"OTHER\"");reject(item,"rowId","\"other\"");
        }
        // Hypotheses is optional; make one valid structured item then duplicate each field.
        JsonObject hypothesis=new JsonObject();hypothesis.addProperty("code","CONTENT_MAY_CONTRIBUTE");hypothesis.addProperty("rowId",source.rows.keySet().iterator().next());
        root.getAsJsonArray("hypotheses").add(hypothesis);String withHypothesis=root.toString();
        WeeklyReportValidator.validate(withHypothesis,source);
        for(String field:List.of("code","rowId"))for(boolean before:new boolean[]{true,false}) {
            String original=hypothesis.toString(),entry="\""+field+"\":"+hypothesis.get(field);
            String changed=before?"{"+entry+","+original.substring(1):original.substring(0,original.length()-1)+","+entry+"}";
            assertThrows(IllegalArgumentException.class,()->WeeklyReportValidator.validate(withHypothesis.replace(original,changed),source));
        }
        String escaped=duplicate(JsonParser.parseString(valid).getAsJsonObject(),"language","la\\u006eguage","\"vi\"",true);
        assertThrows(IllegalArgumentException.class,()->WeeklyReportValidator.validate(escaped,source));
    }
    @Test public void exactlyOneStrictDocumentIsRequiredAndSiblingObjectsKeepTheirOwnNames() {
        WeeklyReportValidator.validate(" \n"+valid+"\t ",source);
        for(String suffix:List.of(valid," null"," //comment"," trailing"))
            assertThrows(IllegalArgumentException.class,()->WeeklyReportValidator.validate(valid+suffix,source));
        assertThrows(IllegalArgumentException.class,()->WeeklyReportValidator.validate(valid.replaceFirst("\\{","{/*comment*/"),source));
    }
}
