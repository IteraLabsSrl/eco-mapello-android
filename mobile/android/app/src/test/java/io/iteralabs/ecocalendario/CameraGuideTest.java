package io.iteralabs.ecocalendario;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CameraGuideTest {
    @Test public void onlyConfidentSupportedObjectsSuggestASearch() {
        assertNull(CameraGuide.query(new MobileNet.Prediction(955, 0.54)));
        assertNull(CameraGuide.query(new MobileNet.Prediction(955, Double.NaN)));
        assertNull(CameraGuide.query(new MobileNet.Prediction(202, 0.99)));
        assertEquals("banana",CameraGuide.query(new MobileNet.Prediction(955,0.96)));
        assertEquals("bottiglia",CameraGuide.query(new MobileNet.Prediction(899,0.95)));
        assertEquals("bottiglia",CameraGuide.query(new MobileNet.Prediction(908,0.95)));
    }

    @Test public void abstainsOnWeakScoresOrEmptyFrames() {
        assertFalse(CameraGuide.hasDetail(new int[]{0,0x010101,0x030303}));
        assertFalse(CameraGuide.hasDetail(new int[]{0x000000,0xffffff}));
        int[] gradient = new int[256];
        for (int i=0; i<gradient.length; i++) gradient[i]=i*0x010101;
        assertTrue(CameraGuide.hasDetail(gradient));
        assertNull(CameraGuide.query(new MobileNet.Prediction(955, 0.79)));
        assertNull(CameraGuide.recognize(new MobileNet.Prediction(202, 0.9),null));
        assertEquals(0,WasteHead.choose(new double[]{0.4,0.5,0.1},0.55f));
        assertEquals(0,WasteHead.choose(new double[]{0.8,0.1,0.1},0.55f));
        assertEquals(2,WasteHead.choose(new double[]{0.1,0.3,0.6},0.55f));
    }

    @Test public void malformedInputsFailClosed() {
        assertThrows(IOException.class, () -> new WasteHead(new ByteArrayInputStream(new byte[64])));
        assertThrows(IllegalArgumentException.class, () -> MobileNet.classify(new ByteArrayInputStream(new byte[0]),new int[0]));
        assertThrows(IOException.class, () -> MobileNet.classify(new ByteArrayInputStream(new byte[0]),new int[160*160]));
    }
}
