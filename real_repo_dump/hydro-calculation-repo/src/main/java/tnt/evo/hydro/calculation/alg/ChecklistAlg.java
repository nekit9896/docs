package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.tnscada.core.meta.config.MetaDataProperties;

@Slf4j
public class ChecklistAlg extends BaseAlgorithm {
    private MetaDataProperties metaProps;
    public ChecklistAlg(Evo evo, MetaDataProperties metaProps) {
        super(evo);
        this.metaProps = metaProps;
    }

    @Override
    protected void calc() {
        var tagsMt = evo.objectNames(".*", MT_TYPE);
        var tagsLu = evo.objectNames(".*", LU_TYPE);
        if (tagsMt.isEmpty() || tagsLu.isEmpty()) {
            log.error("Приложение не видит верхнеуровневые объекты иерархии объектов проекта '{}'.\nПеречень MT={}\nПеречень LU={}", metaProps.getTargetProject(), tagsMt, tagsLu);
            log.error("Проверьте основные настройки проектов. Текущие значения:\ntn-scada.metadata.target-project={}\ntn-scada.metadata.load-projects={}\ntn-scada.metadata.topic={}",
                    metaProps.getTargetProject(), metaProps.getLoadProjects(), metaProps.getTopic());
            log.error("Убедитесь, что Redis-топик '{}' наполнен информацией для проекта '{}'", metaProps.getTopic(), metaProps.getTargetProject());
            if (!metaProps.isDontShowTargetProjectInNames()) {
                log.error("Переведите настройку tn-scada.metadata.dontShowTargetProjectInNames в значение true");
            }
        }
    }
}
