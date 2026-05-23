package dev.agentops.common.event;

import dev.agentops.common.model.Incident;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class DiagnosisCompleteEvent extends ApplicationEvent {
    private final Incident incident;
    private final String diagnosis;
    private final double confidence;

    public DiagnosisCompleteEvent(Object source, Incident incident, String diagnosis, double confidence) {
        super(source);
        this.incident = incident;
        this.diagnosis = diagnosis;
        this.confidence = confidence;
    }
}
