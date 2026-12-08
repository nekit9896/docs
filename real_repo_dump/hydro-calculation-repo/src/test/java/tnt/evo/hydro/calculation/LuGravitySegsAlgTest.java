package tnt.evo.hydro.calculation;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tnt.evo.hydro.calculation.alg.LuGravitySegsAlg;
import tnt.evo.hydro.calculation.prop.MtProps;

import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;

@Slf4j
public class LuGravitySegsAlgTest {
    @Test
    public void getGravitySegsAlg() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {


        List<Float> kmList = Arrays.asList(0f,
                   1f,    2f,    3f,    4f,    5f,    6f,    7f,    8f,    9f,   10f,   11f,   12f,   13f,   14f,   15f,   16f,   17f,   18f,   19f,   20f,   21f,   22f,   23f,   24f,   25f,   26f,   27f,   28f,   29f,   30f,
                  31f,   32f,   33f,   34f,   35f,   36f,   37f,   38f,   39f,   40f,   41f,   42f,   43f,   44f,   45f,   46f,   47f,   48f,   49f,   50f,   51f,   52f,   53f,   54f,   55f,   56f,   57f,   58f,   59f,   60f,
                  61f,   62f,   63f,   64f,   65f,   66f,   67f,   68f,   69f,   70f,   71f,   72f,   73f,   74f,   75f,   76f,   77f,   78f,   79f,   80f,   81f,   82f,   83f,   84f,   85f,   86f,   87f,   88f,   89f,   90f,
                  91f,   92f,   93f,   94f,   95f,   96f,   97f,   98f,   99f,  100f,  101f,  102f,  103f,  104f,  105f,  106f,  107f,  108f,  109f,  110f,  111f,  112f,  113f,  114f,  115f,  116f,  117f,  118f,  119f,  120f,
                 121f,  122f,  123f,  124f,  125f,  126f,  127f,  128f,  129f,  130f,  131f,  132f,  133f,  134f,  135f,  136f,  137f,  138f,  139f,  140f,  141f,  142f,  143f,  144f,  145f,  146f,  147f,  148f,  149f,  150f,
                 151f,  152f,  153f,  154f,  155f,  156f,  157f,  158f,  159f);
        List<Float> hList  = Arrays.asList(2.5f,
                 3.5f,  4.5f,  5.5f,  6.5f,  7.5f,  8.5f,  9.5f, 10.5f, 11.5f, 12.5f, 13.5f, 14.5f, 15.5f, 16.5f, 17.5f, 18.5f, 19.5f, 20.5f, 21.5f, 22.5f, 23.5f, 24.5f, 25.5f, 26.5f, 28.5f, 30.5f, 32.5f, 34.5f, 36.5f, 38.5f,
                40.5f, 42.5f, 44.5f, 46.5f, 48.5f, 50.5f, 52.5f, 54.5f, 56.5f, 58.5f, 60.5f, 62.5f, 64.5f, 66.5f, 65.5f, 64.5f, 63.5f, 62.5f, 61.5f, 60.5f, 59.5f, 58.5f, 57.5f, 56.5f, 55.5f, 54.5f, 53.5f, 52.5f, 51.5f, 50.5f,
                49.5f, 48.5f, 47.5f, 46.5f, 45.5f, 44.5f, 43.5f, 42.5f, 41.5f, 40.5f, 39.5f, 38.5f, 37.5f, 36.5f, 35.5f, 34.5f, 33.5f, 32.5f, 31.5f, 32.5f, 33.5f, 34.5f, 35.5f, 36.5f, 37.5f, 38.5f, 39.5f, 40.5f, 41.5f, 42.5f,
                43.5f, 44.5f, 45.5f, 46.5f, 47.5f, 48.5f, 49.5f, 50.5f, 51.5f,   51f, 50.5f,   50f, 49.5f,   49f, 48.5f,   48f, 47.5f,   47f, 46.5f,   46f, 45.5f,   45f, 44.5f,   44f, 43.5f,   43f, 42.5f,   42f, 41.5f,   41f,
                40.5f,   40f, 39.5f,   39f, 38.5f,   38f, 37.5f,   37f, 36.5f,   36f, 35.5f,   35f, 34.5f,   34f, 33.5f,   33f, 32.5f,   32f, 31.5f,   31f, 30.5f,   30f, 29.5f,   29f, 28.5f,   28f, 27.5f,   27f, 26.5f,   26f,
                25.5f,   25f, 24.5f,   24f, 23.5f,   23f, 22.5f,   22f, 21.5f);

        /*
        т.е.
        высота растёт      с  2.5м до 66.5м на отрезке  0км - 44км
        высота уменьшается с 66.5м до 31.5м на отрезке 44км - 79км
        высота растёт      с 31.5м до 51.5м на отрезке 79км - 99км
        высота уменьшается с 31.5м до 21.5 на отрезке  79км - 159км

        Для простоты понимания километровый шаг совпадает с адресацией массивов с нуля

        Минимумы
          2.5м @  0км   arr[0]
         31.5м @ 79км   arr[79]
         21.5м @ 159км  arr[159]

        Максимумы
          66.5м @ 44км  arr[44]
          51.5м @ 99км  arr[99]
         */



        var algObj = new LuGravitySegsAlg(null);

        var findPeakIndexes = LuGravitySegsAlg.class.getDeclaredMethod("findPeakIndexes", List.class);
        findPeakIndexes.setAccessible(true);
        var calcGravitySegs = LuGravitySegsAlg.class.getDeclaredMethod("calcGravitySegs", Float.class, Float.class, Float.class, Float.class, List.class, List.class, List.class, Float.class);
        calcGravitySegs.setAccessible(true);

        List<Integer> peakIndexes = (List<Integer>) findPeakIndexes.invoke(algObj, hList);
        Assertions.assertEquals(List.of(44,99), peakIndexes);

        float leftKipKm = 5f;
        float rigthKipKm = 150f;

        log.info("Слева-направо, стоячий самотёк");
        float leftKipH = 45f;
        float rigthKipH = 35f;

        var gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                null);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("33.25,44", "44,59", "99,132"), gravityData.gravitySegsList());

        log.info("Слева-направо, движущийся самотёк");
        leftKipH = 70f;
        rigthKipH = 35f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                null);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("44,55.0563393", "99,128.0625"), gravityData.gravitySegsList());


        log.info("Справа-налево, движущийся самотёк");
        leftKipH = 25f;
        rigthKipH = 70f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                null);

       Assertions.assertEquals(44f, gravityData.passPoint());
       Assertions.assertEquals(List.of("23.0975609,44"), gravityData.gravitySegsList());


        log.info("Справа-налево, стоячий самотёк");
        leftKipH = 25f;
        rigthKipH = 45f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                200f);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("22.5,44", "44,59", "99,112"), gravityData.gravitySegsList());

        log.info("Справа-налево, стоячий, левый ровно на профиле");
        leftKipH = 7.5f;
        rigthKipH = 45f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                200f);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("5,44", "44,59", "99,112"), gravityData.gravitySegsList());

        log.info("Справа-налево, стоячий, левый чуть ниже профиля, моделируем погрешность вычислений");
        leftKipH = 7.4999f;
        rigthKipH = 45f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                200f);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("5,44", "44,59", "99,112"), gravityData.gravitySegsList());

        log.info("Справа-налево, стоячий, левый сильно ниже профиля");
        leftKipH = 1f;
        rigthKipH = 45f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                200f);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("5,44", "44,59", "99,112"), gravityData.gravitySegsList());

        log.info("Справа-налево, стоячий, оба чуть ниже профиля, моделируем погрешность вычислений");
        leftKipH = 7.4999f;
        rigthKipH = 25.999f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                200f);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("5,44", "44,59", "99,150"), gravityData.gravitySegsList());

        log.info("Справа-налево, стоячий, оба сильно ниже профиля");
        leftKipH = 1.4999f;
        rigthKipH = 2.999f;
        gravityData = (LuGravitySegsAlg.GravityReport) calcGravitySegs.invoke(algObj,
                leftKipKm,
                rigthKipKm,
                leftKipH,
                rigthKipH,
                kmList,
                hList,
                peakIndexes,
                200f);

        Assertions.assertEquals(44f, gravityData.passPoint());
        Assertions.assertEquals(List.of("5,44", "44,59", "99,150"), gravityData.gravitySegsList());
    }
}
