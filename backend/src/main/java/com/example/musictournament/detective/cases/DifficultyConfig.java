package com.example.musictournament.detective.cases;

import jakarta.persistence.*;

@Entity
@Table(name = "detective_difficulty_configs")
public class DifficultyConfig {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CaseDifficulty difficulty;

    @Column(nullable = false)
    private int targetDistributionPercent;

    @Column(nullable = false)
    private int minSuspects;

    @Column(nullable = false)
    private int maxSuspects;

    @Column(nullable = false)
    private int minChapters;

    @Column(nullable = false)
    private int minDocuments;

    @Column(nullable = false)
    private int minEndings;

    public DifficultyConfig() {}

    public DifficultyConfig(CaseDifficulty difficulty, int targetDistributionPercent,
                            int minSuspects, int maxSuspects, int minChapters, int minDocuments, int minEndings) {
        this.difficulty = difficulty;
        this.targetDistributionPercent = targetDistributionPercent;
        this.minSuspects = minSuspects;
        this.maxSuspects = maxSuspects;
        this.minChapters = minChapters;
        this.minDocuments = minDocuments;
        this.minEndings = minEndings;
    }

    public CaseDifficulty getDifficulty() { return difficulty; }
    public void setDifficulty(CaseDifficulty difficulty) { this.difficulty = difficulty; }
    public int getTargetDistributionPercent() { return targetDistributionPercent; }
    public void setTargetDistributionPercent(int targetDistributionPercent) { this.targetDistributionPercent = targetDistributionPercent; }
    public int getMinSuspects() { return minSuspects; }
    public void setMinSuspects(int minSuspects) { this.minSuspects = minSuspects; }
    public int getMaxSuspects() { return maxSuspects; }
    public void setMaxSuspects(int maxSuspects) { this.maxSuspects = maxSuspects; }
    public int getMinChapters() { return minChapters; }
    public void setMinChapters(int minChapters) { this.minChapters = minChapters; }
    public int getMinDocuments() { return minDocuments; }
    public void setMinDocuments(int minDocuments) { this.minDocuments = minDocuments; }
    public int getMinEndings() { return minEndings; }
    public void setMinEndings(int minEndings) { this.minEndings = minEndings; }
}
