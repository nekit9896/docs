package tnt.evo.hydro.calculation;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tnt.evo.hydro.calculation.alg.LuAlmKipAllLinkAlg;
import tnt.evo.hydro.calculation.prop.MtProps;

import java.lang.reflect.InvocationTargetException;


@Slf4j
public class LuAlmKipAllLinkAlgTest {
    @Test
    public void getAllLinkState() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {

        int countLink = 12;

        var algObj = new LuAlmKipAllLinkAlg(null, new MtProps());

        var method = LuAlmKipAllLinkAlg.class
                .getDeclaredMethod("calcAlmKipAllLink", int.class);
        method.setAccessible(true);

        boolean almKipAllLink = (boolean) method.invoke(algObj, countLink);


        Assertions.assertEquals(almKipAllLink, false);
    }
}
