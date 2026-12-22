package com.example.labreserve.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.LabSaveDTO;
import com.example.labreserve.entity.Lab;
import com.example.labreserve.vo.OptionVO;

import java.util.List;
import java.util.Map;

public interface LabService {

    /** 学生可见：仅启用的实验室 */
    List<Lab> listEnabled();

    /** 学生查看详情：停用则视为不可见 */
    Lab getEnabled(Long id);

    Lab getById(Long id);

    Page<Lab> pageForAdmin(String keyword, long page, long size);

    void save(LabSaveDTO dto);

    void changeStatus(Long id, Integer status);

    void delete(Long id);

    /** 教师：我负责的实验室 */
    List<Lab> listByOwner(Long ownerId);

    /**
     * 教师数据范围校验：教师只能操作自己负责的实验室；管理员放行。
     * 这是行级权限，必须在 Service 层强制执行，不能依赖页面隐藏按钮。
     */
    void checkScope(Long labId, LoginUser operator);

    /** 负责人下拉框选项（只含教师，且不含任何敏感字段） */
    List<OptionVO> listTeacherOptions();

    /** 列表页显示负责人姓名用 */
    Map<Long, String> teacherNameMap();
}
