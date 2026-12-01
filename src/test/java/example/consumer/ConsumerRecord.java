package example.consumer;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class ConsumerRecord {
    @Id
    private Long id;
}
