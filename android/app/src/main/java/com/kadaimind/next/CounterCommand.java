package com.kadaimind.next;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

record CounterCommand(String id, Kind kind, List<Line> lines, String name, int units, long price, Tender tender) {
    enum Kind { BILL, CREDIT, CREDIT_PAYMENT, PRODUCT, STOCK, DEMAND }
    enum Tender {
        CASH("cash"), UPI("upi"), CARD("card"), CREDIT("creditTender"), RECORDED("recordedTender");
        final String label;
        Tender(String label) { this.label = label; }
    }
    record Line(ShopStore.Product product, int quantity) {
        long total() { return product.price() * quantity; }
    }

    static CounterCommand bill(List<Line> lines, Tender tender, String customer) {
        return new CounterCommand(newId(), Kind.BILL, Collections.unmodifiableList(new ArrayList<>(lines)), customer, 0, 0, tender);
    }

    static CounterCommand credit(String customer, long value) {
        return new CounterCommand(newId(), Kind.CREDIT, Collections.emptyList(), customer, 0, value, Tender.CREDIT);
    }

    static CounterCommand creditPayment(String customer, long value) {
        return new CounterCommand(newId(), Kind.CREDIT_PAYMENT, Collections.emptyList(), customer, 0, value, Tender.RECORDED);
    }

    static CounterCommand product(String name, int quantity, long price) {
        return new CounterCommand(newId(), Kind.PRODUCT, Collections.emptyList(), name, quantity, price, Tender.RECORDED);
    }

    static CounterCommand demand(String name, int quantity) {
        return new CounterCommand(newId(), Kind.DEMAND, Collections.emptyList(), name, quantity, 0, Tender.RECORDED);
    }

    static CounterCommand stock(ShopStore.Product product, int quantity) {
        return new CounterCommand(newId(), Kind.STOCK, Collections.singletonList(new Line(product, 0)),
                product.name(), quantity, product.price(), Tender.RECORDED);
    }

    long total() {
        long total = 0;
        for (Line line : lines) total += line.total();
        return total;
    }

    private static String newId() { return UUID.randomUUID().toString(); }

    String details(Language language) {
        return switch (kind) {
            case BILL -> {
                StringBuilder text = new StringBuilder();
                for (Line item : lines) {
                    if (text.length() > 0) text.append(", ");
                    text.append(item.quantity()).append(" × ").append(item.product().label(language));
                }
                yield language.text("billDetails", text.toString(), ShopStore.money(total()),
                        language.text(tender.label) + (name.isEmpty() ? "" : " · " + name));
            }
            case PRODUCT -> language.text("productDetails", name, units, ShopStore.money(price));
            case STOCK -> language.text("stockDetails", lines.get(0).product().label(language), units);
            case CREDIT -> language.text("creditDetails", ShopStore.money(price), name);
            case CREDIT_PAYMENT -> language.text("creditPaymentDetails", ShopStore.money(price), name);
            case DEMAND -> language.text("insDemandRecord", name, units);
        };
    }
}
