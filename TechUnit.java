package com.example.aliwir; // было com.my.rnbarsic

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class TechUnit implements Serializable {
  private static final long serialVersionUID = 1L;

  // Типы передачи крутящего момента
  public static final String[] TRANSMISSION_TYPES = { "Полумуфта", "Шкив", "Моторедуктор" };

  // Типы полумуфт
  public static final String[] COUPLING_TYPES = { "Фланцевая", "Зубчатая", "Кулачковая" };

  // Типы шкивов
  public static final String[] PULLEY_TYPES = { "Клиновые", "Поликлиновые", "Зубчатые", "Плоские",
      "Круглоременные", "Вариаторные" };

  // Типы соединения для моторедуктора
  public static final String[] REDUCER_CONNECTION_TYPES = { "Вал в вал", "Компенсирующей муфтой",
      "Зубчатая передача", "Клиноременная передача" };

  private String id;
  private String name;
  private String location;
  private String operationMode;
  private String connectionPoint;
  private String notes;

  // Передача крутящего момента
  private String transmissionType; // Полумуфта / Шкив / Моторедуктор
  private String couplingType; // Тип полумуфты
  private String pulleyType; // Тип шкива
  private double innerDiameter; // Внутренний диаметр (общий для всех)

  // Параметры для полумуфт
  private double couplingOuterDiameter; // Наружный диаметр полумуфты
  private double couplingLength; // Длина полумуфты
  private int couplingBoltCount; // Количество болтов
  private double couplingBoltDiameter; // Диаметр болтов

  // Параметры для шкивов
  private double pulleyOuterDiameter; // Наружный диаметр шкива
  private double pulleyWidth; // Ширина шкива
  private int pulleyGrooves; // Количество ручьёв
  private double pulleyGrooveAngle; // Угол ручья

  // Параметры для моторедуктора
  private String reducerConnectionType; // Тип соединения моторедуктора
  private double reducerOutputShaftDiameter; // Диаметр выходного вала моторедуктора (мм)
  private double reducerMountingDistance; // Межосевое расстояние (мм)
  private String reducerMountingType; // Тип монтажа моторедуктора

  // Список двигателей с их назначением
  private List<MotorAssignment> motorAssignments;

  // График ремонта
  private List<RepairRecord> repairRecords;

  // Фотографии
  private List<String> electricalSchemes;
  private List<String> controlPanels;
  private List<String> photos;

  public TechUnit() {
    this.id = String.valueOf(System.currentTimeMillis());
    this.motorAssignments = new ArrayList<>();
    this.repairRecords = new ArrayList<>();
    this.electricalSchemes = new ArrayList<>();
    this.controlPanels = new ArrayList<>();
    this.photos = new ArrayList<>();
  }

  // Геттеры и сеттеры
  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getLocation() {
    return location;
  }

  public void setLocation(String location) {
    this.location = location;
  }

  public String getOperationMode() {
    return operationMode;
  }

  public void setOperationMode(String operationMode) {
    this.operationMode = operationMode;
  }

  public String getConnectionPoint() {
    return connectionPoint;
  }

  public void setConnectionPoint(String connectionPoint) {
    this.connectionPoint = connectionPoint;
  }

  public String getNotes() {
    return notes;
  }

  public void setNotes(String notes) {
    this.notes = notes;
  }

  // Передача крутящего момента
  public String getTransmissionType() {
    return transmissionType;
  }

  public void setTransmissionType(String transmissionType) {
    this.transmissionType = transmissionType;
  }

  public String getCouplingType() {
    return couplingType;
  }

  public void setCouplingType(String couplingType) {
    this.couplingType = couplingType;
  }

  public String getPulleyType() {
    return pulleyType;
  }

  public void setPulleyType(String pulleyType) {
    this.pulleyType = pulleyType;
  }

  public double getInnerDiameter() {
    return innerDiameter;
  }

  public void setInnerDiameter(double innerDiameter) {
    this.innerDiameter = innerDiameter;
  }

  public double getCouplingOuterDiameter() {
    return couplingOuterDiameter;
  }

  public void setCouplingOuterDiameter(double couplingOuterDiameter) {
    this.couplingOuterDiameter = couplingOuterDiameter;
  }

  public double getCouplingLength() {
    return couplingLength;
  }

  public void setCouplingLength(double couplingLength) {
    this.couplingLength = couplingLength;
  }

  public int getCouplingBoltCount() {
    return couplingBoltCount;
  }

  public void setCouplingBoltCount(int couplingBoltCount) {
    this.couplingBoltCount = couplingBoltCount;
  }

  public double getCouplingBoltDiameter() {
    return couplingBoltDiameter;
  }

  public void setCouplingBoltDiameter(double couplingBoltDiameter) {
    this.couplingBoltDiameter = couplingBoltDiameter;
  }

  public double getPulleyOuterDiameter() {
    return pulleyOuterDiameter;
  }

  public void setPulleyOuterDiameter(double pulleyOuterDiameter) {
    this.pulleyOuterDiameter = pulleyOuterDiameter;
  }

  public double getPulleyWidth() {
    return pulleyWidth;
  }

  public void setPulleyWidth(double pulleyWidth) {
    this.pulleyWidth = pulleyWidth;
  }

  public int getPulleyGrooves() {
    return pulleyGrooves;
  }

  public void setPulleyGrooves(int pulleyGrooves) {
    this.pulleyGrooves = pulleyGrooves;
  }

  public double getPulleyGrooveAngle() {
    return pulleyGrooveAngle;
  }

  public void setPulleyGrooveAngle(double pulleyGrooveAngle) {
    this.pulleyGrooveAngle = pulleyGrooveAngle;
  }

  // Параметры моторедуктора
  public String getReducerConnectionType() {
    return reducerConnectionType;
  }

  public void setReducerConnectionType(String reducerConnectionType) {
    this.reducerConnectionType = reducerConnectionType;
  }

  public double getReducerOutputShaftDiameter() {
    return reducerOutputShaftDiameter;
  }

  public void setReducerOutputShaftDiameter(double reducerOutputShaftDiameter) {
    this.reducerOutputShaftDiameter = reducerOutputShaftDiameter;
  }

  public double getReducerMountingDistance() {
    return reducerMountingDistance;
  }

  public void setReducerMountingDistance(double reducerMountingDistance) {
    this.reducerMountingDistance = reducerMountingDistance;
  }

  public String getReducerMountingType() {
    return reducerMountingType;
  }

  public void setReducerMountingType(String reducerMountingType) {
    this.reducerMountingType = reducerMountingType;
  }

  public List<MotorAssignment> getMotorAssignments() {
    return motorAssignments;
  }

  public void setMotorAssignments(List<MotorAssignment> motorAssignments) {
    this.motorAssignments = motorAssignments;
  }

  public void addMotorAssignment(MotorAssignment assignment) {
    this.motorAssignments.add(assignment);
  }

  public void removeMotorAssignment(String motorId) {
    this.motorAssignments.removeIf(a -> a.getMotorId().equals(motorId));
  }

  public List<RepairRecord> getRepairRecords() {
    return repairRecords;
  }

  public void setRepairRecords(List<RepairRecord> repairRecords) {
    this.repairRecords = repairRecords;
  }

  public void addRepairRecord(RepairRecord record) {
    this.repairRecords.add(record);
  }

  public void removeRepairRecord(int index) {
    if (index >= 0 && index < repairRecords.size()) {
      repairRecords.remove(index);
    }
  }

  public List<String> getElectricalSchemes() {
    return electricalSchemes;
  }

  public void setElectricalSchemes(List<String> electricalSchemes) {
    this.electricalSchemes = electricalSchemes;
  }

  public void addElectricalScheme(String path) {
    this.electricalSchemes.add(path);
  }

  public void removeElectricalScheme(String path) {
    this.electricalSchemes.remove(path);
  }

  public List<String> getControlPanels() {
    return controlPanels;
  }

  public void setControlPanels(List<String> controlPanels) {
    this.controlPanels = controlPanels;
  }

  public void addControlPanel(String path) {
    this.controlPanels.add(path);
  }

  public void removeControlPanel(String path) {
    this.controlPanels.remove(path);
  }

  public List<String> getPhotos() {
    return photos;
  }

  public void setPhotos(List<String> photos) {
    this.photos = photos;
  }

  public void addPhoto(String path) {
    this.photos.add(path);
  }

  public void removePhoto(String path) {
    this.photos.remove(path);
  }

  public String getDisplayName() {
    return name + " (" + location + ")";
  }

  // Внутренний класс для назначения двигателя
  public static class MotorAssignment implements Serializable {
    private static final long serialVersionUID = 1L;
    private String motorId;
    private String motorBrand;
    private double motorPower;
    private int motorRpm;
    private String purpose;

    public MotorAssignment() {
    }

    public MotorAssignment(String motorId, String motorBrand, double motorPower, int motorRpm,
        String purpose) {
      this.motorId = motorId;
      this.motorBrand = motorBrand;
      this.motorPower = motorPower;
      this.motorRpm = motorRpm;
      this.purpose = purpose;
    }

    public String getMotorId() {
      return motorId;
    }

    public void setMotorId(String motorId) {
      this.motorId = motorId;
    }

    public String getMotorBrand() {
      return motorBrand;
    }

    public void setMotorBrand(String motorBrand) {
      this.motorBrand = motorBrand;
    }

    public double getMotorPower() {
      return motorPower;
    }

    public void setMotorPower(double motorPower) {
      this.motorPower = motorPower;
    }

    public int getMotorRpm() {
      return motorRpm;
    }

    public void setMotorRpm(int motorRpm) {
      this.motorRpm = motorRpm;
    }

    public String getPurpose() {
      return purpose;
    }

    public void setPurpose(String purpose) {
      this.purpose = purpose;
    }

    public String getDisplayName() {
      return motorBrand + " (" + motorPower + " кВт, " + motorRpm + " об/мин) - " + purpose;
    }
  }

  // Внутренний класс для записи ремонта
  public static class RepairRecord implements Serializable {
    private static final long serialVersionUID = 1L;
    private String motorId;
    private String motorBrand;
    private long repairDate;
    private String workDescription;
    private String repairType;

    public RepairRecord() {
    }

    public RepairRecord(String motorId, String motorBrand, long repairDate, String workDescription,
        String repairType) {
      this.motorId = motorId;
      this.motorBrand = motorBrand;
      this.repairDate = repairDate;
      this.workDescription = workDescription;
      this.repairType = repairType;
    }

    public String getMotorId() {
      return motorId;
    }

    public void setMotorId(String motorId) {
      this.motorId = motorId;
    }

    public String getMotorBrand() {
      return motorBrand;
    }

    public void setMotorBrand(String motorBrand) {
      this.motorBrand = motorBrand;
    }

    public long getRepairDate() {
      return repairDate;
    }

    public void setRepairDate(long repairDate) {
      this.repairDate = repairDate;
    }

    public String getWorkDescription() {
      return workDescription;
    }

    public void setWorkDescription(String workDescription) {
      this.workDescription = workDescription;
    }

    public String getRepairType() {
      return repairType;
    }

    public void setRepairType(String repairType) {
      this.repairType = repairType;
    }

    public String getDisplayDate() {
      return new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
          .format(new java.util.Date(repairDate));
    }

    public String getDisplayName() {
      return motorBrand + " - " + repairType + " (" + getDisplayDate() + ")";
    }
  }
}