package com.ultikits.plugins.chat.utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;


/**
 * Registry bootstrap and small fixtures for standalone logic tests.
 */
@SuppressWarnings("PMD.AvoidAccessibilityAlteration")
public final class ChatTestHelper {

    private ChatTestHelper() {
    }

    public static void setUp() {
        MockBukkit.mock();
    }

    public static void tearDown() {
        MockBukkit.unmock();
    }

    /**
     * Create a mock Player with basic properties.
     */
    public static Player createMockPlayer(String name, UUID uuid) {
        Player player = mock(Player.class);
        lenient().when(player.getName()).thenReturn(name);
        lenient().when(player.getUniqueId()).thenReturn(uuid);
        lenient().when(player.hasPermission(anyString())).thenReturn(false);
        lenient().when(player.getDisplayName()).thenReturn(name);

        World world = mock(World.class);
        lenient().when(world.getName()).thenReturn("world");
        Location location = new Location(world, 100.5, 64.0, -200.5);
        lenient().when(player.getLocation()).thenReturn(location);
        lenient().when(player.getWorld()).thenReturn(world);
        lenient().when(player.getServer()).thenReturn(Bukkit.getServer());

        return player;
    }

    /**
     * Create a mock Player at a specific location.
     */
    public static Player createMockPlayerAt(String name, UUID uuid, World world, double x, double y, double z) {
        Player player = createMockPlayer(name, uuid);
        Location loc = new Location(world, x, y, z);
        lenient().when(player.getLocation()).thenReturn(loc);
        lenient().when(player.getWorld()).thenReturn(world);
        return player;
    }

    /**
     * Create a mock World.
     */
    public static World createMockWorld(String name) {
        World world = mock(World.class);
        lenient().when(world.getName()).thenReturn(name);
        return world;
    }

    // --- Reflection helpers ---

    public static void setField(Object target, String fieldName, Object value) throws Exception {
        Class<?> clazz = target.getClass();
        while (clazz != null) {
            try {
                Field field = clazz.getDeclaredField(fieldName);
                field.setAccessible(true); // NOPMD
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                clazz = clazz.getSuperclass();
            }
        }
        throw new NoSuchFieldException("Field " + fieldName + " not found");
    }

    public static Object getField(Object target, String fieldName) throws Exception {
        Class<?> clazz = target.getClass();
        while (clazz != null) {
            try {
                Field field = clazz.getDeclaredField(fieldName);
                field.setAccessible(true); // NOPMD
                return field.get(target);
            } catch (NoSuchFieldException e) {
                clazz = clazz.getSuperclass();
            }
        }
        throw new NoSuchFieldException("Field " + fieldName + " not found");
    }

    public static Object getStaticField(Class<?> clazz, String fieldName) throws Exception {
        Field field = clazz.getDeclaredField(fieldName);
        field.setAccessible(true); // NOPMD
        return field.get(null);
    }
}
