package br.dev.valtersilva.eifreela.intelligence;

import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ProcessingAnalysis {
    private final Analyses analyses;

    ProcessingAnalysis(Analyses analyses) { this.analyses = analyses; }

    public Result evaluate(UUID opportunity, UUID snapshot) {
        var current = analyses.view(opportunity);
        if (!snapshot.equals(current.snapshotId())) return null;
        if (current.latest() == null || current.latest().stale()) {
            current = analyses.run(opportunity, new Analyses.Run(false, false, snapshot, null, false),true);
        }
        if (!snapshot.equals(current.snapshotId()) || current.latest().stale()) return null;
        var match = current.latest().output().matching();
        return new Result(match.score(), match.coverage(), match.requirementKnowledge(),
            !match.blockers().isEmpty(), !match.pending().isEmpty(), current.latest().mode().equals("AI"));
    }

    public static String safeNotificationText(String text) { return Extraction.redact(text); }

    public record Result(Integer score, int coverage, Integer knowledge, boolean blocked, boolean pending, boolean analyzedWithAi) {}
}
