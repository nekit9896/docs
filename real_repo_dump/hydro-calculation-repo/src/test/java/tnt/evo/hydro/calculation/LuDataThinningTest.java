package tnt.evo.hydro.calculation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;
import com.google.common.primitives.Floats;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tnt.evo.hydro.calculation.alg.LuDataThinningAlg;
import tnt.evo.hydro.calculation.prop.MtProps;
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
public class LuDataThinningTest {
    @Test
    public void readWithDeduplicationTest() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        Map<String, TagInfo> tagToTagInfo = getTagInfoMap();

        float[] kmMarks = new float[] {0.0f, 0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 7.0f, 8.0f, 9.0f, 10.0f, 11.0f, 11.1f, 11.2f, 11.5f, 12.0f};
        float[] d1Marks = new float[] {1.0f, 1.1f,   1f,   1f,   1f,   1f,   1f,   2f,   2f,   2f,   3f,    3f,    4f,    5f,    6f,    7f,    7f};
        float[] d2Marks = new float[] {0.8f, 1.1f,   1f,   1f,   1f,   8f,   8f,   2f,   2f,   2f,   3f,    3f,    4f,    5f,    6f,    7f,    7f};

        float[] kmMarksExpectedAfterDeduplication =
                          new float[] {0.0f, 0.5f, 1.0f,      3.0f, 4.0f, 5.0f, 6.0f,       8.0f, 9.0f, 10.0f, 11.0f, 11.1f, 11.2f, 11.5f, 12.0f};

        TagInfo tagInfoKm = tagToTagInfo.get("default_project:test_1.ValueDynFloat1");
        TagInfo tagInfoD1 = tagToTagInfo.get("default_project:test_1.ValueDynFloat2");
        TagInfo tagInfoD2 = tagToTagInfo.get("default_project:test_1.ValueDynFloat3");
        Tag tagKm = TagImpl.of(tagInfoKm);
        Tag tagD1 = TagImpl.of(tagInfoD1);
        Tag tagD2 = TagImpl.of(tagInfoD2);
        TagValue tvKm = ProtoTagValueImpl.of(tagKm, arrayToList(kmMarks));
        TagValue tvD1 = ProtoTagValueImpl.of(tagD1, arrayToList(d1Marks));
        TagValue tvD2 = ProtoTagValueImpl.of(tagD2, arrayToList(d2Marks));

        var initialPipeLengthRaw = kmMarks[kmMarks.length-1] - kmMarks[0];

        var algObj = new LuDataThinningAlg(null, new MtProps());
        var method = LuDataThinningAlg.class
                .getDeclaredMethod("getPipeSlices", TagValue.class, TagValue.class, TagValue.class);
        method.setAccessible(true);
        Triple<LinkedList<LuDataThinningAlg.Slice>, Integer, Float>
                slicesData = (Triple<LinkedList<LuDataThinningAlg.Slice>, Integer, Float>) method.invoke(algObj, tvKm, tvD1, tvD2);
        var slices = slicesData.getLeft();
        var initialCapacity = slicesData.getMiddle();
        var initialPipeLength = slicesData.getRight();

        var deduplicatedKmList = slices.stream().map(s -> s.km()).collect(Collectors.toList());
        float[] deduplicatedKmArray = Floats.toArray(deduplicatedKmList);
        float deduplicatedPipeLength = slices.getLast().km() - slices.getFirst().km();

        Assertions.assertEquals(kmMarks.length, initialCapacity);
        Assertions.assertTrue(Arrays.equals(kmMarksExpectedAfterDeduplication, deduplicatedKmArray));
        Assertions.assertEquals(initialPipeLength, deduplicatedPipeLength);
        Assertions.assertEquals(initialPipeLengthRaw, deduplicatedPipeLength);
    }


    @Test
    public void interpolationThinningTest()
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        var slices = new LinkedList<LuDataThinningAlg.Slice>();
        slices.add(new LuDataThinningAlg.Slice(0, 10, 0));
        slices.add(new LuDataThinningAlg.Slice(1, 9, 1));
        slices.add(new LuDataThinningAlg.Slice(2, 8, 2));
        slices.add(new LuDataThinningAlg.Slice(3, 7, 3));
        slices.add(new LuDataThinningAlg.Slice(4, 6, 4));
        slices.add(new LuDataThinningAlg.Slice(5, 5, 5));
        slices.add(new LuDataThinningAlg.Slice(6, 4, 6));
        slices.add(new LuDataThinningAlg.Slice(7, 3, 7));

        slices.add(new LuDataThinningAlg.Slice(8, 4, 6));
        slices.add(new LuDataThinningAlg.Slice(9, 5, 5));

        slices.add(new LuDataThinningAlg.Slice(10, 0, 10));

        var slicesExpected = new LinkedList<LuDataThinningAlg.Slice>();
        slicesExpected.add(new LuDataThinningAlg.Slice(0, 10, 0));
        slicesExpected.add(new LuDataThinningAlg.Slice(7, 3, 7));
        slicesExpected.add(new LuDataThinningAlg.Slice(9, 5, 5));
        slicesExpected.add(new LuDataThinningAlg.Slice(10, 0, 10));

        var initialPipeLength = slices.getLast().km() - slices.getFirst().km();
        var algObj = new LuDataThinningAlg(null, new MtProps());
        Method method = algObj.getClass()
                .getDeclaredMethod("thinByInterpolation", LinkedList.class);
        method.setAccessible(true);
        method.invoke(algObj,slices);
        var thinnedPipeLength = slices.getLast().km() - slices.getFirst().km();
        Assertions.assertEquals(initialPipeLength, thinnedPipeLength);
        Assertions.assertEquals(slicesExpected, slices);
    }

    @Test
    public void scaleThinningTest()
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        var slices = new LinkedList<LuDataThinningAlg.Slice>();
        slices.add(new LuDataThinningAlg.Slice(0, 10, 0));
        //шаги меньше 1/3000 длины, монотонно
        slices.add(new LuDataThinningAlg.Slice(1, 9, 1));
        slices.add(new LuDataThinningAlg.Slice(1.001f, 8, 2));
        slices.add(new LuDataThinningAlg.Slice(1.002f, 7, 3));

        slices.add(new LuDataThinningAlg.Slice(4, 6, 4));
        slices.add(new LuDataThinningAlg.Slice(5, 5, 5));
        //монотонность нарушена
        slices.add(new LuDataThinningAlg.Slice(6, 4, 6));
        slices.add(new LuDataThinningAlg.Slice(6.001f, 3, 7));
        slices.add(new LuDataThinningAlg.Slice(6.002f, 4, 6));
        //тут огромный шаг по километрам, но всё ещё монотонно
        slices.add(new LuDataThinningAlg.Slice(9, 5, 5));
        //кончик трубы должен выжить
        slices.add(new LuDataThinningAlg.Slice(10, 0, 10));
        slices.add(new LuDataThinningAlg.Slice(10.001f, 0, 10));

        var slicesExpected = new LinkedList<LuDataThinningAlg.Slice>();
        slicesExpected.add(new LuDataThinningAlg.Slice(0, 10, 0));
        slicesExpected.add(new LuDataThinningAlg.Slice(1, 9, 1));
        slicesExpected.add(new LuDataThinningAlg.Slice(4, 6, 4));
        slicesExpected.add(new LuDataThinningAlg.Slice(5, 5, 5));
        slicesExpected.add(new LuDataThinningAlg.Slice(6, 4, 6));
        slicesExpected.add(new LuDataThinningAlg.Slice(6.001f, 3, 7));
        slicesExpected.add(new LuDataThinningAlg.Slice(9, 5, 5));
        slicesExpected.add(new LuDataThinningAlg.Slice(10, 0, 10));
        slicesExpected.add(new LuDataThinningAlg.Slice(10.001f, 0, 10));

        var initialPipeLength = slices.getLast().km() - slices.getFirst().km();
        var algObj = new LuDataThinningAlg(null, new MtProps());
        Method method = algObj.getClass()
                .getDeclaredMethod("thinByScale", LinkedList.class);
        method.setAccessible(true);
        method.invoke(algObj,slices);
        var thinnedPipeLength = slices.getLast().km() - slices.getFirst().km();
        Assertions.assertEquals(initialPipeLength, thinnedPipeLength);
        Assertions.assertEquals(slicesExpected, slices);
    }
    private static List<Float> arrayToList(float[] array) {
        List<Float> result = new ArrayList<>(array.length);
        for (float f : array) {
            result.add(Float.valueOf(f));
        }
        return result;
    }
    private static Map<String, TagInfo> getTagInfoMap() {
        Map<String, TagInfo> tagToTagInfo = new HashMap<>();

            var root = new ParameterIdentifier(
                    1,
                    -1,
                    "TEST",
                    ValueAttrType.FOLDER.getValueAttrType(),
                    "Test structure"
            );
            var parameterFloat = new ParameterIdentifier(
                    2,
                    1,
                    "ValueFloat",
                    ValueAttrType.FLOAT.getValueAttrType(),
                    "Any Float Data"
            );
            var parameterBool = new ParameterIdentifier(
                    3,
                    1,
                    "ValueBoolean",
                    ValueAttrType.BOOL.getValueAttrType(),
                    "Any Boolean Data"
            );
            var parameterDynFloat1 = new ParameterIdentifier(
                    4,
                    1,
                    "ValueDynFloat1",
                    ValueAttrType.DYN_FLOAT.getValueAttrType(),
                    "Any Dyn Float Data"
            );
        var parameterDynFloat2 = new ParameterIdentifier(
                5,
                1,
                "ValueDynFloat2",
                ValueAttrType.DYN_FLOAT.getValueAttrType(),
                "Any Dyn Float Data"
        );
        var parameterDynFloat3 = new ParameterIdentifier(
                6,
                1,
                "ValueDynFloat3",
                ValueAttrType.DYN_FLOAT.getValueAttrType(),
                "Any Dyn Float Data"
        );
            List<ParameterIdentifier> parameterIdentifierList = new ArrayList<>();
            parameterFloat.setParent(root);
            parameterDynFloat1.setParent(root);
            parameterDynFloat2.setParent(root);
            parameterDynFloat3.setParent(root);
            parameterBool.setParent(root);
            parameterIdentifierList.add(root);
            root.makeFullName();

            var childParams = Set.of(parameterFloat, parameterBool,
                    parameterDynFloat1,
                    parameterDynFloat2,
                    parameterDynFloat3
            );

            for (var c: childParams) {
                root.addChild(c);
                parameterIdentifierList.add(c);
                c.makeFullName();
            }

            var type = new ObjectTypeIdentifier(1, "TEST", parameterIdentifierList);

            var topic = new TopicIdentifier(1, "KAFKA_TOPIC");
            for (int i = 1; i <= 2; i++) {
                var object = new ObjectIdentifier(i, type, "test_" + i, "label_test_" + i);

                //objectIdentifierMap.put(object.getName(), object);

                for (var c: childParams) {
                    var attr = new AttributeIdentifier(
                            object,
                            c,
                            Attributes.Value,
                            topic,
                            DescentRule.node
                    );

                    var key = TnMsg.Key.newBuilder()
                            .setSystemId(0)
                            .setObjectId(object.getId())
                            .setParameterId(c.getId())
                            .setAttrId(Attributes.Value.getAttrId())
                            .build();

                    var tagInfo = new TagInfo(key, attr);

                    tagToTagInfo.put(tagInfo.getTagName(), tagInfo);
                }
            }
            return tagToTagInfo;
    }
}
