package com.david.ex2lite;

import android.car.Car;
import android.car.hardware.CarPropertyValue;
import android.car.hardware.property.CarPropertyManager;
import android.content.Context;
import android.util.Log;

/**
 * Acceso mínimo al carro: modo de manejo, regeneración, marcha y frenado automático (AEB).
 * IDs del VHAL del IHU629G (Geely EX2), tomados de assef/meu-ex2 (MIT).
 */
public final class CarLink {
    static final String T = "EX2Lite";

    /** Eco=+1, Comfort=+2, Sport=+3 (áreas 0/1). */
    public static final int DRIVE = 570491136;
    /** Baja=+1, Media=+2, Alta=+3 (áreas 0/1). */
    public static final int REGEN = 537003264;
    /** Frenado automático de emergencia, 1 = encendido (área 0). */
    public static final int AEB = 557858874;
    /** Marcha: 1=N 2=R 4=P 8=D. */
    public static final int GEAR = 289408001;
    public static final int GEAR_PARK = 4;

    private CarPropertyManager cpm;
    private Object audio;

    public boolean connect(Context c) {
        if (cpm != null) return true;
        try {
            Car car = Car.createCar(c);
            if (!car.isConnected()) {
                try { car.connect(); } catch (Throwable ignored) {}
            }
            for (int i = 0; i < 50 && !car.isConnected(); i++) {
                try { Thread.sleep(100); } catch (InterruptedException ignored) {}
            }
            cpm = (CarPropertyManager) car.getCarManager(Car.PROPERTY_SERVICE);
            try { audio = car.getCarManager("audio"); } catch (Throwable ignored) { audio = null; }
            return cpm != null;
        } catch (Throwable t) {
            Log.w(T, "connect", t);
            cpm = null;
            return false;
        }
    }

    private Integer readInt(int id) {
        for (int a : new int[]{0, 1}) {
            try { return cpm.getIntProperty(id, a); } catch (Throwable ignored) {}
        }
        return null;
    }

    private boolean writeInt(int id, int val) {
        boolean ok = false;
        for (int a : new int[]{0, 1}) {
            try { cpm.setIntProperty(id, a, val); ok = true; } catch (Throwable ignored) {}
        }
        return ok;
    }

    /** 1..3, o -1 si no se pudo leer. */
    public int drive() { Integer v = cpm == null ? -1 + DRIVE : readInt(DRIVE); return v == null ? -1 : v - DRIVE; }
    public int regen() { Integer v = cpm == null ? -1 + REGEN : readInt(REGEN); return v == null ? -1 : v - REGEN; }

    public boolean setDrive(int level) { return cpm != null && level >= 1 && level <= 3 && writeInt(DRIVE, DRIVE + level); }
    public boolean setRegen(int level) { return cpm != null && level >= 1 && level <= 3 && writeInt(REGEN, REGEN + level); }

    /** true si está en P o si no se puede saber (así no se bloquea por no poder leer la marcha). */
    public boolean inParkOrUnknown() {
        if (cpm == null) return true;
        for (int a : new int[]{0, 1, 16777216}) {
            try { return cpm.getIntProperty(GEAR, a) == GEAR_PARK; } catch (Throwable ignored) {}
        }
        return true;
    }

    /** Modo del sonido de advertencia (AVAS): 0 = mudo, otro número = un sonido. null si no se pudo leer. Solo lectura. */
    public Integer avasMode() {
        try { return (Integer) audio.getClass().getMethod("getAVASMode").invoke(audio); } catch (Throwable t) { return null; }
    }

    // ---- lectura y escritura genéricas (para el monitor en vivo)
    public Integer getInt(int id, int area) {
        if (cpm == null) return null;
        try { return cpm.getIntProperty(id, area); } catch (Throwable t) { return null; }
    }

    public Float getFloat(int id, int area) {
        if (cpm == null) return null;
        try { return cpm.getFloatProperty(id, area); } catch (Throwable t) { return null; }
    }

    public boolean setInt(int id, int area, int value) {
        if (cpm == null) return false;
        try { cpm.setIntProperty(id, area, value); return true; } catch (Throwable t) { Log.w(T, "setInt", t); return false; }
    }

    /** 1 encendido, 0 apagado, -1 no se pudo leer. */
    public int aebState() {
        if (cpm == null) return -1;
        try {
            CarPropertyValue<?> v = cpm.getProperty(AEB, 0);
            if (v == null) return -1;
            Object o = v.getValue();
            if (o instanceof Boolean) return ((Boolean) o) ? 1 : 0;
            return ((Number) o).intValue() != 0 ? 1 : 0;
        } catch (Throwable t) { return -1; }
    }

    /** Solo se ofrece ENCENDER: apagar un sistema de seguridad automáticamente en cada arranque no es una opción. */
    public boolean setAebOn() {
        if (cpm == null) return false;
        try { cpm.setIntProperty(AEB, 0, 1); return true; } catch (Throwable t) { Log.w(T, "aeb", t); return false; }
    }
}
