package com.jxust.grade.dto.stats;

/** 分数分布桶：label 为 <60/60-69/70-79/80-89/90-100，count 为落入该桶的已发布成绩条数（按 effectiveTotal）。 */
public record BucketCount(String label, long count) {
}