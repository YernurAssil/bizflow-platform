package kz.bizflow.procurement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import kz.bizflow.common.crypto.EncryptedStringConverter;
import kz.bizflow.common.jpa.BaseEntity;

@Entity
@Table(name = "suppliers")
public class Supplier extends BaseEntity {

    @Column(nullable = false)
    private String name;

    @Convert(converter = EncryptedStringConverter.class)
    private String bin;

    @Column(name = "bin_hash")
    private String binHash;

    @Column(name = "contact_person")
    private String contactPerson;

    @Convert(converter = EncryptedStringConverter.class)
    private String phone;

    private String email;
    private String address;

    @Column(name = "payment_terms_days")
    private int paymentTermsDays;

    @Column(name = "lead_time_days")
    private int leadTimeDays = 3;

    private int rating = 3;
    private boolean active = true;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBin() { return bin; }
    public void setBin(String bin) { this.bin = bin; }
    public String getBinHash() { return binHash; }
    public void setBinHash(String binHash) { this.binHash = binHash; }
    public String getContactPerson() { return contactPerson; }
    public void setContactPerson(String contactPerson) { this.contactPerson = contactPerson; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public int getPaymentTermsDays() { return paymentTermsDays; }
    public void setPaymentTermsDays(int paymentTermsDays) { this.paymentTermsDays = paymentTermsDays; }
    public int getLeadTimeDays() { return leadTimeDays; }
    public void setLeadTimeDays(int leadTimeDays) { this.leadTimeDays = leadTimeDays; }
    public int getRating() { return rating; }
    public void setRating(int rating) { this.rating = rating; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
