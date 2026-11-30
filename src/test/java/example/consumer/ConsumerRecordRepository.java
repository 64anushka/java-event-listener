package example.consumer;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumerRecordRepository extends JpaRepository<ConsumerRecord, Long> {
}
