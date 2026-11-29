package com.municipal.tracker.repository;
import com.municipal.tracker.model.ComplaintLinkEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ComplaintLinkEventRepository extends JpaRepository<ComplaintLinkEvent, Long> {
    List<ComplaintLinkEvent> findByComplaintIdOrderByCreatedAtAscIdAsc(Long complaintId);
}
