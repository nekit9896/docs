package tnt.evo.hydro.calculation;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tnt.evo.hydro.calculation.alg.LuIndicatorLinkAlg;
import tnt.evo.hydro.calculation.prop.MtProps;

import java.lang.reflect.InvocationTargetException;
import java.util.HashSet;
import java.util.Set;

@Slf4j
public class LuIndicatorLinkAlgTest {
    private final Set<String> dataLuList = new HashSet<>();
    @Test
    public void getIndicatorLinkState() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {

        var algObj = new LuIndicatorLinkAlg(null, new MtProps());

        var method = LuIndicatorLinkAlg.class
                .getDeclaredMethod("calcIndicatorLinkState", boolean.class, boolean.class);
        method.setAccessible(true);

        int indicatorLink = (int) method.invoke(algObj, false, true);



        System.out.println(indicatorLink);
        Assertions.assertEquals(indicatorLink, 1);

    }
}
