package com.itmecasey.bei.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Optional;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.ISubtypeManager;
import mezz.jei.api.ingredients.subtypes.UidContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests JEI-parity plugin APIs: subtype registration/lookup and screen handler GuiProperties. */
class JeiParityApiTest {
    @BeforeEach
    void reset() {
        JeiRegistry.clear();
        JeiScreens.clearHandlers();
    }

    @Test
    @SuppressWarnings("unchecked")
    void subtypeRegistrationStoresAndQueriesInterpreter() {
        IIngredientTypeWithSubtypes<Object, Object> fakeType = (IIngredientTypeWithSubtypes<Object, Object>) Proxy.newProxyInstance(
                IIngredientTypeWithSubtypes.class.getClassLoader(),
                new Class<?>[] { IIngredientTypeWithSubtypes.class },
                (p, m, a) -> switch (m.getName()) {
                    case "getBaseClass", "getIngredientClass" -> Object.class;
                    case "getBase" -> a[0];
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    case "toString" -> "FakeType";
                    default -> null;
                });
        Object key = new Object();
        Object other = new Object();
        ISubtypeInterpreter<Object> interp = (ISubtypeInterpreter<Object>) Proxy.newProxyInstance(
                ISubtypeInterpreter.class.getClassLoader(),
                new Class<?>[] { ISubtypeInterpreter.class },
                (p, m, a) -> switch (m.getName()) {
                    case "getSubtypeData" -> "custom-data";
                    case "getLegacyStringSubtypeInfo" -> "custom-legacy";
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    case "toString" -> "FakeInterp";
                    default -> null;
                });
        JeiRegistry.SUBTYPES.put(key, interp);
        assertEquals(1, JeiRegistry.SUBTYPES.size());

        ISubtypeManager mgr = (ISubtypeManager) JeiRegistry.subtypeManager(ISubtypeManager.class);
        assertEquals("custom-data", mgr.getSubtypeData(fakeType, key, UidContext.Ingredient));
        assertNull(mgr.getSubtypeData(fakeType, other, UidContext.Ingredient));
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
            public Object apply(String screen) {
                return fakeProps;
            }
        };

        JeiScreens.addScreenHandler(String.class, handler);
        Optional<Object> hit = JeiScreens.guiProperties("my-screen");
        assertTrue(hit.isPresent());
        assertNotNull(hit.get());
        assertEquals(fakeProps, hit.get());

        Optional<Object> miss = JeiScreens.guiProperties(12345);
        assertFalse(miss.isPresent());
    }
}
