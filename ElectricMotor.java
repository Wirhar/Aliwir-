package com.example.aliwir; // ★ было com.my.rnbarsic

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// ... весь класс без изменений (модель чистая, без внешних зависимостей)

public class ElectricMotor implements Serializable {
    private static final long serialVersionUID = 1L;

    // Стандартные обороты для электродвигателей
    public static final int[] STANDARD_RPM = {
        3000, 1500, 1000, 750, 600, 500,
        375, 300, 250, 200, 150, 120,
        100, 75, 60, 50, 40, 30,
        20, 15, 10, 5
    };

    // Типы подшипников
    public static final String[] BEARING_TYPES = {
        "Качения",
        "Скольжения"
    };

    // Режимы работы
    public static final String[] OPERATION_MODES = {
        "S1 - продолжительный",
        "S2 - кратковременный",
        "S3 - повторно-кратковременный",
        "S4 - повторно-кратковременный с частыми пусками",
        "S5 - повторно-кратковременный с электрическим торможением",
        "S6 - перемежающийся",
        "S7 - перемежающийся с частыми пусками",
        "S8 - перемежающийся с изменением нагрузки",
        "S9 - с ударными нагрузками"
    };

    // Климатические исполнения
    public static final String[] CLIMATE_TYPES = {
        "У - умеренный климат",
        "УХЛ - умеренный и холодный климат",
        "ХЛ - холодный климат",
        "Т - тропический климат",
        "О - общеклиматическое",
        "М - морской климат",
        "В - всеклиматическое"
    };

    // Способы возбуждения для двигателей постоянного тока
    public static final String[] EXCITATION_TYPES = {
        "Независимое",
        "Параллельное",
        "Последовательное",
        "Смешанное"
    };

    // Основные параметры
    private String id;
    private String brand;
    private double power;
    private int rpm;
    private String motorType;
    private double efficiency;
    private double powerFactor;           // cos φ (только для асинхронных и синхронных)
    private String connectionType;
    private double currentStar;
    private double voltageStar;
    private double currentDelta;
    private double voltageDelta;
    private String ipRating;
    private double weight;
    private String mountingType;
    private String bearingFront;
    private String bearingRear;
    private double shaftDiameter;
    private double shaftLength;
    private double mountingHoleDistance;
    private double mountingHoleWidth;
    private double mountingHoleLength;
    private double flangeDiameter;
    private double centerHeight;
    
    // НОВЫЕ ПОЛЯ
    private String bearingType;           // Тип подшипника (качения/скольжения)
    private String operationMode;         // Режим работы
    private String climateType;           // Климатическое исполнение
    private double mountingHoleDiameter;  // Диаметр крепёжных отверстий (мм)
    private double keywayWidth;           // Ширина шпоночного паза (мм)
    private double keywayDepth;           // Глубина шпоночного паза (мм)
    
    // Для синхронных двигателей
    private double rotorCurrent;          // Ток ротора (А)
    private double rotorVoltage;          // Напряжение ротора (В) - НОВОЕ ПОЛЕ
    
    // Для двигателей постоянного тока
    private String excitationType;        // Способ возбуждения
    private double armatureCurrent;       // Ток якоря (А)
    private double excitationCurrent;     // Ток возбуждения (А)
    private double armatureVoltage;       // Напряжение якоря (В)
    private double excitationVoltage;     // Напряжение возбуждения (В)
    
    private List<String> photoPaths;

    public ElectricMotor() {
        this.photoPaths = new ArrayList<>();
        this.id = String.valueOf(System.currentTimeMillis());
    }

    public ElectricMotor(String brand, double power, int rpm, String motorType) {
        this();
        this.brand = brand;
        this.power = power;
        this.rpm = rpm;
        this.motorType = motorType;
    }

    // ==================== ГЕТТЕРЫ И СЕТТЕРЫ ====================
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }

    public double getPower() { return power; }
    public void setPower(double power) { this.power = power; }

    public int getRpm() { return rpm; }
    public void setRpm(int rpm) { this.rpm = rpm; }

    public String getMotorType() { return motorType; }
    public void setMotorType(String motorType) { this.motorType = motorType; }

    public double getEfficiency() { return efficiency; }
    public void setEfficiency(double efficiency) { this.efficiency = efficiency; }

    public double getPowerFactor() { return powerFactor; }
    public void setPowerFactor(double powerFactor) { this.powerFactor = powerFactor; }

    public String getConnectionType() { return connectionType; }
    public void setConnectionType(String connectionType) { this.connectionType = connectionType; }

    public double getCurrentStar() { return currentStar; }
    public void setCurrentStar(double currentStar) { this.currentStar = currentStar; }

    public double getVoltageStar() { return voltageStar; }
    public void setVoltageStar(double voltageStar) { this.voltageStar = voltageStar; }

    public double getCurrentDelta() { return currentDelta; }
    public void setCurrentDelta(double currentDelta) { this.currentDelta = currentDelta; }

    public double getVoltageDelta() { return voltageDelta; }
    public void setVoltageDelta(double voltageDelta) { this.voltageDelta = voltageDelta; }

    public String getIpRating() { return ipRating; }
    public void setIpRating(String ipRating) { this.ipRating = ipRating; }

    public double getWeight() { return weight; }
    public void setWeight(double weight) { this.weight = weight; }

    public String getMountingType() { return mountingType; }
    public void setMountingType(String mountingType) { this.mountingType = mountingType; }

    public String getBearingFront() { return bearingFront; }
    public void setBearingFront(String bearingFront) { this.bearingFront = bearingFront; }

    public String getBearingRear() { return bearingRear; }
    public void setBearingRear(String bearingRear) { this.bearingRear = bearingRear; }

    public double getShaftDiameter() { return shaftDiameter; }
    public void setShaftDiameter(double shaftDiameter) { this.shaftDiameter = shaftDiameter; }

    public double getShaftLength() { return shaftLength; }
    public void setShaftLength(double shaftLength) { this.shaftLength = shaftLength; }

    public double getMountingHoleDistance() { return mountingHoleDistance; }
    public void setMountingHoleDistance(double mountingHoleDistance) { this.mountingHoleDistance = mountingHoleDistance; }

    public double getMountingHoleWidth() { return mountingHoleWidth; }
    public void setMountingHoleWidth(double mountingHoleWidth) { this.mountingHoleWidth = mountingHoleWidth; }

    public double getMountingHoleLength() { return mountingHoleLength; }
    public void setMountingHoleLength(double mountingHoleLength) { this.mountingHoleLength = mountingHoleLength; }

    public double getFlangeDiameter() { return flangeDiameter; }
    public void setFlangeDiameter(double flangeDiameter) { this.flangeDiameter = flangeDiameter; }

    public double getCenterHeight() { return centerHeight; }
    public void setCenterHeight(double centerHeight) { this.centerHeight = centerHeight; }

    // НОВЫЕ ГЕТТЕРЫ И СЕТТЕРЫ
    public String getBearingType() { return bearingType; }
    public void setBearingType(String bearingType) { this.bearingType = bearingType; }

    public String getOperationMode() { return operationMode; }
    public void setOperationMode(String operationMode) { this.operationMode = operationMode; }

    public String getClimateType() { return climateType; }
    public void setClimateType(String climateType) { this.climateType = climateType; }

    public double getMountingHoleDiameter() { return mountingHoleDiameter; }
    public void setMountingHoleDiameter(double mountingHoleDiameter) { this.mountingHoleDiameter = mountingHoleDiameter; }

    public double getKeywayWidth() { return keywayWidth; }
    public void setKeywayWidth(double keywayWidth) { this.keywayWidth = keywayWidth; }

    public double getKeywayDepth() { return keywayDepth; }
    public void setKeywayDepth(double keywayDepth) { this.keywayDepth = keywayDepth; }

    public double getRotorCurrent() { return rotorCurrent; }
    public void setRotorCurrent(double rotorCurrent) { this.rotorCurrent = rotorCurrent; }

    public double getRotorVoltage() { return rotorVoltage; }
    public void setRotorVoltage(double rotorVoltage) { this.rotorVoltage = rotorVoltage; }

    public String getExcitationType() { return excitationType; }
    public void setExcitationType(String excitationType) { this.excitationType = excitationType; }

    public double getArmatureCurrent() { return armatureCurrent; }
    public void setArmatureCurrent(double armatureCurrent) { this.armatureCurrent = armatureCurrent; }

    public double getExcitationCurrent() { return excitationCurrent; }
    public void setExcitationCurrent(double excitationCurrent) { this.excitationCurrent = excitationCurrent; }

    public double getArmatureVoltage() { return armatureVoltage; }
    public void setArmatureVoltage(double armatureVoltage) { this.armatureVoltage = armatureVoltage; }

    public double getExcitationVoltage() { return excitationVoltage; }
    public void setExcitationVoltage(double excitationVoltage) { this.excitationVoltage = excitationVoltage; }

    public List<String> getPhotoPaths() { return photoPaths; }
    public void setPhotoPaths(List<String> photoPaths) { this.photoPaths = photoPaths; }
    public void addPhotoPath(String path) { this.photoPaths.add(path); }
    public void removePhotoPath(String path) { this.photoPaths.remove(path); }

    public String getDisplayName() {
        return brand + " | " + power + " кВт | " + rpm + " об/мин";
    }

    public static int[] getStandardRpm() {
        return STANDARD_RPM;
    }

    public static String[] getBearingTypes() {
        return BEARING_TYPES;
    }

    public static String[] getOperationModes() {
        return OPERATION_MODES;
    }

    public static String[] getClimateTypes() {
        return CLIMATE_TYPES;
    }

    public static String[] getExcitationTypes() {
        return EXCITATION_TYPES;
    }
}