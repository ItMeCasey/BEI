package com.itmecasey.bei.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Optional;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests JEI-parity plugin APIs without requiring Forge bootstrap. */
class JeiParityApiTest {
    interface FakeSubtypeManager {
        String getSubtypeInfo(Object type, Object ingredient, UidContext context);
    }

    @BeforeEach
    void reset() {
        JeiRegistry.clear();
        JeiScreens.clearHandlers();
    }

    @Test
    void subtypeRegistrationStoresAndQueriesInterpreter() {
        Object fakeType = new Object();
        Object key = new Object();
        Object other = new Object();
        IIngredientSubtypeInterpreter<Object> interp = (ingredient, context) -> "custom-info";
        JeiRegistry.SUBTYPES.put(key, interp);
        assertEquals(1, JeiRegistry.SUBTYPES.size());

        FakeSubtypeManager mgr = (FakeSubtypeManager) JeiRegistry.subtypeManager(FakeSubtypeManager.class);
        assertEquals("custom-info", mgr.getSubtypeInfo(fakeType, key, UidContext.Ingredient));
        assertEquals("", mgr.getSubtypeInfo(fakeType, other, UidContext.Ingredient));
    }

    @Test
    void screenHandlerReturnsGuiPropertiesForMatchingScreen() {
        Object fakeProps = Proxy.newProxyInstance(
                IGuiProperties.class.getClassLoader(),
                new Class<?>[] { IGuiProperties.class },
                (p, m, a) -> switch (m.getName()) {
                    case "getGuiLeft" -> 10;
                    case "getGuiTop" -> 20;
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    case "toString" -> "FakeProps";
                    default -> null;
                });
        Object handler = new Object() {
            @SuppressWarnings("unused")
            public Object apply(String screen) { return fakeProps; }
        };
        JeiScreens.addScreenHandler(String.class, handler);
        Optional<Object> hit = JeiScreens.guiProperties("my-screen");
        assertTrue(hit.isPresent());
        assertNotNull(hit.get());
        assertEquals(fakeProps, hit.get());
        assertFalse(JeiScreens.guiProperties(12345).isPresent());
    }
}
