package com.tea.model;
import com.tea.util.Codes;
import java.sql.Date;

public class Payment {
    private int id;
    private String code;
    private int supplierId;
    private int adminId;
    private Date paymentDate;
    private String status;

    public Payment(int id, String code, int supplierId, int adminId, Date paymentDate, String status) {
        this.id = id;
        this.code = code;
        this.supplierId = supplierId;
        this.adminId = adminId;
        this.paymentDate = paymentDate;
        this.status = status;
    }
    public int getId() { return id; }
    public String getCode() { return code; }
    public int getSupplierId() { return supplierId; }
    public int getAdminId() { return adminId; }
    public String getAdminCode() { return adminId > 0 ? Codes.admin(adminId) : "-"; }
    public Date getPaymentDate() { return paymentDate; }
    public String getStatus() { return status; }

    /** Shown in the Collection Record window's Payment drop-down, e.g. "P002 - Due". */
    @Override
    public String toString() {
        return code + " - " + (status != null ? status : "Due") + (adminId > 0 ? " (" + getAdminCode() + ")" : "");
    }
}
