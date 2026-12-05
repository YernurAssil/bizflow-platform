package kz.bizflow.crm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import kz.bizflow.common.crypto.EncryptedStringConverter;
import kz.bizflow.common.jpa.BaseEntity;

@Entity
@Table(name = "clients")
public class Client extends BaseEntity {

    public enum Type { PERSON, COMPANY }

    public enum Segment { RETAIL, WHOLESALE, VIP }

    public enum Source { WEBSITE, REFERRAL, MARKETPLACE, COLD_CALL, SOCIAL, OTHER }

    public enum Status { ACTIVE, INACTIVE }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(nullable = false)
    private String name;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "iin_bin")
    private String iinBin;

    @Column(name = "iin_bin_hash")
    private String iinBinHash;

    @Convert(converter = EncryptedStringConverter.class)
    private String phone;

    private String email;
    private String address;

    @Enumerated(EnumType.STRING)
    private Segment segment = Segment.RETAIL;

    @Enumerated(EnumType.STRING)
    private Source source = Source.OTHER;

    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;

    @Column(name = "manager_username")
    private String managerUsername;

    private String notes;

    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getIinBin() { return iinBin; }
    public void setIinBin(String iinBin) { this.iinBin = iinBin; }
    public String getIinBinHash() { return iinBinHash; }
    public void setIinBinHash(String iinBinHash) { this.iinBinHash = iinBinHash; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public Segment getSegment() { return segment; }
    public void setSegment(Segment segment) { this.segment = segment; }
    public Source getSource() { return source; }
    public void setSource(Source source) { this.source = source; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getManagerUsername() { return managerUsername; }
    public void setManagerUsername(String managerUsername) { this.managerUsername = managerUsername; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
