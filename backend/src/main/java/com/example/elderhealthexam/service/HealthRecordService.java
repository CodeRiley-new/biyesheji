package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.HealthRecordDTO;
import com.example.elderhealthexam.dto.HealthRecordQuery;
import com.example.elderhealthexam.entity.HealthRecord;
import com.example.elderhealthexam.vo.HealthRecordVO;

/**
 * 体检报告服务。
 */
public interface HealthRecordService extends IService<HealthRecord> {

    /** 分页查询报告（按角色限定数据范围） */
    Page<HealthRecordVO> pageRecord(HealthRecordQuery query);

    /** 报告详情 */
    HealthRecordVO getDetail(Long id);

    /** 根据预约单查询报告，不存在返回 null */
    HealthRecordVO getByAppointmentId(Long appointmentId);

    /**
     * 提交体检报告。
     *
     * <p>仅接单的医护人员可提交；提交后预约状态自动流转为「已完成」。</p>
     *
     * @param dto 报告数据
     * @return 新报告 ID
     */
    Long submitRecord(HealthRecordDTO dto);

    /**
     * 修改报告（仅出报告的医生本人或管理员）。
     */
    void updateRecord(HealthRecordDTO dto);

    /**
     * 计算 BMI。
     *
     * @param heightCm 身高（cm）
     * @param weightKg 体重（kg）
     * @return BMI，参数不合法时返回 null
     */
    java.math.BigDecimal calcBmi(java.math.BigDecimal heightCm, java.math.BigDecimal weightKg);
}
