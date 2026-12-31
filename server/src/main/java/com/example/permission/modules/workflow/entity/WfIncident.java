package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_incident")
public class WfIncident {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long taskId;
    private Long eventId;
    private String incidentType;
    private String title;
    private String detail;
    private String nodeId;
    private Integer status;
    private Long ownerId;
    private String ownerName;
    private String handleNote;
    @Version
    private Integer lockVersion;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
