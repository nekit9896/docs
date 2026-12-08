package tnt.evo.hydro.calculation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;
import com.google.common.primitives.Floats;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.commons.lang3.tuple.Triple;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tnt.evo.hydro.calculation.alg.LuDataThinningAlg;
import tnt.evo.hydro.calculation.alg.LuMaxAllowablePAlg;
import tnt.evo.hydro.calculation.prop.FormattingProps;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.utils.PressureFormatter;
import tnt.evoscada.api.data.Attributes;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.manager.data.ProtoTagValueImpl;
import tnt.evoscada.manager.data.TagImpl;
import tnt.tnscada.core.message.protobuf.TnMsg;
import tnt.tnscada.core.message.type.DescentRule;
import tnt.tnscada.core.message.type.ValueAttrType;
import tnt.tnscada.core.meta.entity.*;
import tnt.tnscada.core.tag.TagInfo;

@Slf4j
public class LuMaxAllowablePAlgTest {

    @Test
    public void overrideLimitsTest()
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        List<Float> defaultLimits = List.of(5f, 6f, 7f,       10f, 11f,    10f);
        List<Float> km            = List.of(1f, 2f, 3f,       7f,  8f,     10f);
        Map<Pair<Float, Float>, Float> manualLimits = Map.of(
                Pair.of(5f,9f),  3f, //по дыркам
                Pair.of(12f,15f),1f, //за пределами справа
                Pair.of(0f,0.5f),0f,//за пределами слева
                Pair.of(2f,2f),      1f //  единичная отметка
        );
        var algObj = new LuMaxAllowablePAlg(null, new MtProps(), new PressureFormatter(new FormattingProps()));

        Method method = algObj.getClass()
                .getDeclaredMethod("applyCorrections",List.class, List.class, Map.class);
        method.setAccessible(true);
        List<Float> result =
                (List<Float>) method.invoke(algObj, defaultLimits, km, manualLimits);
        Assertions.assertEquals(List.of(0f, 1f, 3f,       3f, 3f,    1f), result);

        List<Float> resultEmptyOverride =
                (List<Float>) method.invoke(algObj, defaultLimits, km, Map.of());
        Assertions.assertEquals(defaultLimits, resultEmptyOverride);

    }

}
