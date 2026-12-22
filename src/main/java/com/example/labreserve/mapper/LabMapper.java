package com.example.labreserve.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.labreserve.entity.Lab;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LabMapper extends BaseMapper<Lab> {

    /**
     * 删除实验室前的占用检查：只要有过预约就不允许物理删除。
     */
    @Select("SELECT COUNT(*) FROM reservation WHERE lab_id = #{labId}")
    Long selectReservationCount(@Param("labId") Long labId);
}
