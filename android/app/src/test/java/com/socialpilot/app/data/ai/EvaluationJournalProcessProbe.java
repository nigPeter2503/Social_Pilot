package com.socialpilot.app.data.ai;

import com.socialpilot.app.domain.contract.ai.AiTaskType;
import java.io.File;
import java.util.Map;

/** Separate JVM file-lock/recovery probe. Synthetic only; no gateway, key or provider. */
public final class EvaluationJournalProcessProbe {
    public static void main(String[] args) throws Exception {
        var permit=new EvaluationRunner.Permit("campaign","child-"+args[1],"child-run",
                "5f4e1d16862753fdccf10fbb24066d3c53ba3abd","SYNTHETIC_QA","STANDARD_PAID",
                "fixture-gemini","fixture-price",EvaluationRunner.Kind.COMMENTS,
                Map.of(args[1],AiTaskType.COMMENT_CLASSIFICATION),1,1,Long.MAX_VALUE);
        System.out.println("READY_TO_LOCK");System.out.flush();
        new EvaluationRunJournal(new File(args[0])).reserve(permit,args[1],AiTaskType.COMMENT_CLASSIFICATION,1,1000);
        System.out.println("SYNTHETIC_RESERVED");
    }
}
