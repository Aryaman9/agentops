package dev.agentops.common.event;

import dev.agentops.common.model.Incident;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class AnomalyDetectedEvent extends ApplicationEvent {
    private final Incident incident;

    public AnomalyDetectedEvent(Object source, Incident incident) {
        super(source);
        this.incident = incident;
    }
}
