package com.ward.hospital.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "support_faq_entries")
public class SupportFaqEntry extends BaseEntity {

    @Column(name = "question", nullable = false, length = 300)
    private String question;

    @Column(name = "answer", nullable = false, length = 4000)
    private String answer;

    protected SupportFaqEntry() {
    }

    public SupportFaqEntry(String question, String answer) {
        this.question = question;
        this.answer = answer;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public void update(String question, String answer) {
        this.question = question;
        this.answer = answer;
    }
}
