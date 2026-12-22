package com.example.labreserve.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.labreserve.entity.Reservation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ReservationMapper extends BaseMapper<Reservation> {

    /**
     * 条件更新 = 乐观并发控制（ADR-03）。
     * 影响行数为 0 说明状态已被别人改过，调用方据此返回 409。
     * 这里手写 SQL 而不是 updateById，是因为 updateById 会跳过 null 字段，
     * 而释放槽位必须把 active_flag 置成 NULL。
     */
    @Update("UPDATE reservation SET status = #{newStatus}, " +
            "active_flag = #{activeFlag,jdbcType=TINYINT}, " +
            "approver_id = #{approverId,jdbcType=BIGINT}, approve_time = NOW(), " +
            "reject_reason = #{rejectReason,jdbcType=VARCHAR} " +
            "WHERE id = #{id} AND status = #{oldStatus}")
    int updateApproval(@Param("id") Long id,
                       @Param("oldStatus") String oldStatus,
                       @Param("newStatus") String newStatus,
                       @Param("activeFlag") Integer activeFlag,
                       @Param("approverId") Long approverId,
                       @Param("rejectReason") String rejectReason);

    /**
     * 取消：状态变更 + 释放槽位。
     */
    @Update("UPDATE reservation SET status = 'CANCELLED', active_flag = NULL, cancel_time = NOW() " +
            "WHERE id = #{id} AND status = #{oldStatus}")
    int cancel(@Param("id") Long id, @Param("oldStatus") String oldStatus);
}
