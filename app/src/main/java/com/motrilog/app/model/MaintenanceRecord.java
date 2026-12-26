package com.motrilog.app.model;

/** One row of the "maintenance_records" table. */
public class MaintenanceRecord {
    public long id;
    public long vehicleId;
    /** Key from ServiceTypes, e.g. "OIL_CHANGE". */
    public String serviceType;
    /** yyyy-MM-dd */
    public String serviceDate;
    public long odometer;
    public double cost;
    public String workshopName;
    public String workshopPhone;
    public String notes;
    public String receiptPhotoPath;
    /** yyyy-MM-dd: the day its type, date and odometer were typed. Null for a service from before the app kept it. */
    public String recordedOn;
}
