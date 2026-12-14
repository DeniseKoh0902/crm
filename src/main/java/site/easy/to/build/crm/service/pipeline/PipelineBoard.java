package site.easy.to.build.crm.service.pipeline;

import org.springframework.data.domain.Page;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;

import java.util.List;
import java.util.Map;

public record PipelineBoard(Page<Lead> page, Map<PipelineStage, List<Lead>> leadsByStage) {
}
