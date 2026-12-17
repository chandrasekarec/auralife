package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReceiptService {
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;

    public ReceiptService(JdbcTemplate jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    @Transactional
    public Map<String, Object> ensureReceipt(UUID paymentId, UUID actor) {
        Map<String, Object> payment = jdbc.query("""
            SELECT p.id,p.customer_id,p.invoice_id,p.case_episode_id,p.healing_plan_id,
              p.amount,p.currency,p.payment_method,p.status,p.payment_reference,p.received_by
            FROM auralife.payments p WHERE p.id=? FOR UPDATE
            """, (rs, row) -> {
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("id",rs.getObject("id",UUID.class));
                m.put("customerId",rs.getObject("customer_id",UUID.class));
                m.put("invoiceId",rs.getObject("invoice_id",UUID.class));
                m.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
                m.put("healingPlanId",rs.getObject("healing_plan_id",UUID.class));
                m.put("amount",rs.getBigDecimal("amount"));
                m.put("currency",rs.getString("currency").trim());
                m.put("method",rs.getString("payment_method"));
                m.put("status",rs.getString("status"));
                m.put("reference",rs.getString("payment_reference"));
                m.put("receivedBy",rs.getObject("received_by",UUID.class));
                return m;
            }, paymentId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,"PAYMENT_NOT_FOUND","Payment was not found."));

        String status=(String) payment.get("status");
        if (!"PAID".equals(status) && !"REFUNDED".equals(status)) {
            throw new ApiException(HttpStatus.CONFLICT,"PAYMENT_NOT_VERIFIED","A receipt can only be generated for verified payments.");
        }

        UUID existing = jdbc.query("""
            SELECT id FROM auralife.payment_receipts WHERE payment_id=? FOR UPDATE
            """,(rs,row)->rs.getObject("id",UUID.class),paymentId).stream().findFirst().orElse(null);
        if (existing != null) return Map.of("id",existing,"paymentId",paymentId,"status","EXISTS");

        Map<String,Object> settings=jdbc.queryForMap("""
            SELECT receipt_prefix,currency FROM auralife.receipt_settings WHERE id=1
            """);
        int year=OffsetDateTime.now(ZoneId.of("Asia/Kolkata")).getYear();
        long sequence=jdbc.queryForObject("SELECT nextval('auralife.receipt_number_seq')",Long.class);
        String receiptNumber=String.format("%s-%d-%06d",
            ((String)settings.get("receipt_prefix")).trim().toUpperCase(),year,sequence);

        UUID receiptId=jdbc.queryForObject("""
            INSERT INTO auralife.payment_receipts(payment_id,receipt_number,receipt_status,generated_by,pdf_generated_at)
            VALUES (?, ?, 'PAID', ?, now()) RETURNING id
            """,UUID.class,paymentId,receiptNumber,actor);
        jdbc.update("UPDATE auralife.payments SET receipt_number=? WHERE id=?",receiptNumber,paymentId);
        audit(actor,"PAYMENT_RECEIPT_GENERATED","PAYMENT_RECEIPT",receiptId,
            Map.of("paymentId",paymentId,"receiptNumber",receiptNumber));

        Map<String,Object> customer=jdbc.queryForMap("""
            SELECT full_name,guest_email,phone_e164 FROM auralife.customers WHERE id=?
            """,payment.get("customerId"));
        String customerName=(String)customer.get("full_name");
        String text="Dear "+customerName+",\n\nThank you for your payment to AuraLife.\n\n"
            +"Your payment of ₹"+payment.get("amount")+" has been successfully received.\n\n"
            +"Receipt Number: "+receiptNumber+"\n\n"
            +"Please find your payment receipt attached.\n\nThank you,\nAuraLife";
        notifications.enqueueCustomerEvent(
            (UUID)payment.get("customerId"),customerName,(String)customer.get("guest_email"),
            (String)customer.get("phone_e164"),(UUID)payment.get("caseEpisodeId"),
            receiptId,"PAYMENT_RECEIPT","PAYMENT_RECEIPT","Your AuraLife payment receipt",
            text,"payment-receipt:"+paymentId,
            Map.of("customerName",customerName,"amount",payment.get("amount").toString(),
                "receiptNumber",receiptNumber));
        return Map.of("id",receiptId,"paymentId",paymentId,"receiptNumber",receiptNumber,"status","GENERATED");
    }

    @Transactional(readOnly=true)
    public Map<String,Object> dashboard(String search, String from, String to) {
        StringBuilder where=new StringBuilder(" WHERE 1=1 ");
        List<Object> args=new ArrayList<>();
        if(search!=null&&!search.isBlank()){
            where.append(" AND (r.receipt_number ILIKE ? OR c.full_name ILIKE ? OR c.phone_e164 ILIKE ? OR p.payment_reference ILIKE ?) ");
            String term="%"+search.trim()+"%";args.add(term);args.add(term);args.add(term);args.add(term);
        }
        if(from!=null&&!from.isBlank()){where.append(" AND r.created_at >= (?::date::timestamptz) ");args.add(from);}
        if(to!=null&&!to.isBlank()){where.append(" AND r.created_at < (?::date + 1)::timestamptz ");args.add(to);}
        Long total=jdbc.queryForObject("SELECT count(*) FROM auralife.payment_receipts r JOIN auralife.payments p ON p.id=r.payment_id JOIN auralife.customers c ON c.id=p.customer_id"+where,Long.class,args.toArray());
        List<Map<String,Object>> rows=jdbc.query("""
            SELECT r.id,r.receipt_number,r.receipt_status,r.created_at,
              p.id AS payment_id,p.amount,p.currency,p.payment_method,p.status,p.payment_reference,p.paid_at,
              c.id AS customer_id,c.full_name AS customer_name,c.phone_e164,
              COALESCE((
                SELECT string_agg(d.status,',' ORDER BY d.created_at DESC)
                FROM (SELECT DISTINCT ON(channel) channel,status,created_at
                      FROM auralife.notification_deliveries
                      WHERE entity_type='PAYMENT_RECEIPT' AND entity_id=r.id
                      ORDER BY channel,created_at DESC) d
              ),'NOT_SENT') AS delivery_status
            FROM auralife.payment_receipts r
            JOIN auralife.payments p ON p.id=r.payment_id
            JOIN auralife.customers c ON c.id=p.customer_id
            """+where+" ORDER BY r.created_at DESC LIMIT 500",
            (rs,row)->{
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("id",rs.getObject("id",UUID.class));
                m.put("receiptNumber",rs.getString("receipt_number"));
                m.put("receiptStatus",rs.getString("receipt_status"));
                m.put("paymentId",rs.getObject("payment_id",UUID.class));
                m.put("customerId",rs.getObject("customer_id",UUID.class));
                m.put("customerName",rs.getString("customer_name"));
                m.put("mobile",rs.getString("phone_e164"));
                m.put("amount",rs.getBigDecimal("amount"));
                m.put("currency",rs.getString("currency").trim());
                m.put("method",rs.getString("payment_method"));
                m.put("paymentStatus",rs.getString("status"));
                m.put("paymentReference",rs.getString("payment_reference"));
                m.put("paidAt",rs.getObject("paid_at",OffsetDateTime.class));
                m.put("createdAt",rs.getObject("created_at",OffsetDateTime.class));
                m.put("deliveryStatus",rs.getString("delivery_status"));
                return m;
            },args.toArray());
        Map<String,Object> cards=jdbc.queryForMap("""
            SELECT
              (SELECT count(*) FROM auralife.payment_receipts) AS total_receipts,
              (SELECT count(*) FROM auralife.payment_receipts
               WHERE created_at >= date_trunc('day', now() AT TIME ZONE 'Asia/Kolkata') AT TIME ZONE 'Asia/Kolkata') AS today_receipts,
              (SELECT COALESCE(sum(p.amount),0) FROM auralife.payment_receipts r JOIN auralife.payments p ON p.id=r.payment_id
               WHERE p.status IN ('PAID','REFUNDED')) AS amount_received,
              (SELECT COALESCE(sum(amount),0) FROM auralife.payments WHERE status='PENDING') AS pending_payments,
              (SELECT COALESCE(sum(amount),0) FROM auralife.refund_requests WHERE status='COMPLETED') AS refunded_payments
            """);
        cards.put("receipts",rows);
        cards.put("totalElements",total==null?0L:total);
        return cards;
    }

    @Transactional
    public void resend(UUID paymentId, UUID actor) {
        UUID receiptId=jdbc.query("""
            SELECT id FROM auralife.payment_receipts WHERE payment_id=? FOR UPDATE
            """,(rs,row)->rs.getObject("id",UUID.class),paymentId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,"RECEIPT_NOT_FOUND","Receipt was not found."));
        ensureReceipt(paymentId,actor);
        Map<String,Object> payment=jdbc.queryForMap("""
            SELECT p.customer_id,p.case_episode_id,p.amount,c.full_name,c.guest_email,c.phone_e164,r.receipt_number
            FROM auralife.payments p JOIN auralife.customers c ON c.id=p.customer_id
            JOIN auralife.payment_receipts r ON r.payment_id=p.id WHERE p.id=?
            """,paymentId);
        notifications.enqueueCustomerEvent(
            (UUID)payment.get("customer_id"),(String)payment.get("full_name"),
            (String)payment.get("guest_email"),(String)payment.get("phone_e164"),
            (UUID)payment.get("case_episode_id"),receiptId,"PAYMENT_RECEIPT","PAYMENT_RECEIPT",
            "Your AuraLife payment receipt",
            "Dear "+payment.get("full_name")+" ,\n\nPlease find your payment receipt "+
                payment.get("receipt_number")+" for ₹"+payment.get("amount")+" attached.\n\nThank you,\nAuraLife",
            "payment-receipt-resend:"+paymentId+":"+System.currentTimeMillis(),
            Map.of("customerName",(String)payment.get("full_name"),"amount",payment.get("amount").toString(),
                "receiptNumber",(String)payment.get("receipt_number")));
        audit(actor,"PAYMENT_RECEIPT_RESENT","PAYMENT_RECEIPT",receiptId,
            Map.of("receiptId",receiptId,"paymentId",paymentId));
    }

    @Transactional(readOnly=true)
    public Map<String,Object> settings() {
        return jdbc.queryForMap("SELECT * FROM auralife.receipt_settings WHERE id=1");
    }

    @Transactional
    public Map<String,Object> updateSettings(Map<String,Object> request, UUID actor) {
        String[] allowed={"businessName","logoUrl","address","contactNumber","email","gstin",
            "receiptPrefix","footerMessage","refundPolicy","currency","dateFormat","templateName"};
        StringBuilder set=new StringBuilder();
        List<Object> args=new ArrayList<>();
        Map<String,String> columns=Map.ofEntries(
            java.util.Map.entry("businessName","business_name"),java.util.Map.entry("logoUrl","logo_url"),
            java.util.Map.entry("address","address"),java.util.Map.entry("contactNumber","contact_number"),
            java.util.Map.entry("email","email"),java.util.Map.entry("gstin","gstin"),
            java.util.Map.entry("receiptPrefix","receipt_prefix"),java.util.Map.entry("footerMessage","footer_message"),
            java.util.Map.entry("refundPolicy","refund_policy"),java.util.Map.entry("currency","currency"),
            java.util.Map.entry("dateFormat","date_format"),java.util.Map.entry("templateName","template_name"));
        for(String key:allowed){
            if(!request.containsKey(key))continue;
            if(set.length()>0)set.append(",");
            set.append(columns.get(key)).append("=?");
            args.add(request.get(key));
        }
        if(set.length()==0)return settings();
        args.add(actor);
        jdbc.update("UPDATE auralife.receipt_settings SET "+set+",updated_by=?,updated_at=now() WHERE id=1",args.toArray());
        audit(actor,"RECEIPT_SETTINGS_UPDATED","RECEIPT_SETTINGS",UUID.fromString("00000000-0000-0000-0000-000000000001"),
            request);
        return settings();
    }

    private void audit(UUID actor,String action,String module,UUID id,Map<String,?> newValue){
        jdbc.update("""
            INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,previous_value,new_value,operation_result,metadata)
            VALUES (?, 'ADMIN', ?, ?, NULL, ?::jsonb, 'SUCCESS', '{}'::jsonb)
            """,actor,action,module,id,json(newValue));
    }
    private String json(Map<String,?> value){
        try{return new tools.jackson.databind.ObjectMapper().writeValueAsString(value);}
        catch(tools.jackson.core.JacksonException e){throw new IllegalArgumentException(e);}
    }
}
