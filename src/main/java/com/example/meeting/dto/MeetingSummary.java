package com.example.meeting.dto;

import java.util.List;

/** LLM 输出的结构化纪要 */
public class MeetingSummary {

    /** 3-8 条要点，每条不超过 30 字 */
    private List<String> keyPoints;
    /** 待办事项 */
    private List<TodoItem> todos;
    /** 已达成的决策 */
    private List<String> decisions;
    /** 一句话总结 */
    private String summary;

    public MeetingSummary() {}

    public static class TodoItem {
        private String task;
        private String owner;
        /** 截止日期字符串，没说就是 null */
        private String deadline;
        public TodoItem() {}
        public TodoItem(String task, String owner, String deadline) {
            this.task = task; this.owner = owner; this.deadline = deadline;
        }
        public String getTask() { return task; }
        public void setTask(String task) { this.task = task; }
        public String getOwner() { return owner; }
        public void setOwner(String owner) { this.owner = owner; }
        public String getDeadline() { return deadline; }
        public void setDeadline(String deadline) { this.deadline = deadline; }
    }

    // Getters & Setters
    public List<String> getKeyPoints() { return keyPoints; }
    public void setKeyPoints(List<String> keyPoints) { this.keyPoints = keyPoints; }
    public List<TodoItem> getTodos() { return todos; }
    public void setTodos(List<TodoItem> todos) { this.todos = todos; }
    public List<String> getDecisions() { return decisions; }
    public void setDecisions(List<String> decisions) { this.decisions = decisions; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    // Builder
    public static Builder builder() { return new Builder(); }
    public static class Builder {
        private MeetingSummary s = new MeetingSummary();
        public Builder keyPoints(List<String> v) { s.keyPoints = v; return this; }
        public Builder todos(List<TodoItem> v) { s.todos = v; return this; }
        public Builder decisions(List<String> v) { s.decisions = v; return this; }
        public Builder summary(String v) { s.summary = v; return this; }
        public MeetingSummary build() { return s; }
    }
}
