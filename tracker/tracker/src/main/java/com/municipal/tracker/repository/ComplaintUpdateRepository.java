package com.municipal.tracker.repository;

import com.municipal.tracker.model.ComplaintUpdate;
import com.municipal.tracker.model.ComplaintStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ComplaintUpdateRepository extends JpaRepository<ComplaintUpdate, Long> {
    List<ComplaintUpdate> findByComplaintIdOrderByCreatedAtAscIdAsc(Long complaintId);
    List<ComplaintUpdate> findByComplaintIdInAndStatusOrderByCreatedAtAsc(List<Long> ids, ComplaintStatus status);
}
