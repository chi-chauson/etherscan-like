package com.indexer.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.ContainerProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * Kafka configuration — dual-bus topology.
 *
 * Serialization uses JSON (String key, String value) in this implementation.
 * In production, replace with Avro + Confluent Schema Registry:
 *   key-serializer:   StringSerializer
 *   value-serializer: KafkaAvroSerializer
 * and configure schema.registry.url.
 *
 * Topic partition counts match the design doc:
 *   Bus 1 blocks/traces: 32 partitions (keyed by chainId:blockNum)
 *   Bus 1 txs/logs:      64 partitions
 *   Bus 2 blocks/reorgs: 32 / 8 partitions
 *   Bus 2 activity/xfer: 64 partitions (keyed by address)
 */
@Configuration
@EnableKafka
public class KafkaConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    // ---- Producer -------------------------------------------------------

    @Bean
    public ProducerFactory<String, String> producerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.RETRIES_CONFIG, 3);
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        return new DefaultKafkaProducerFactory<>(props);
    }

    @Bean
    public KafkaTemplate<String, String> kafkaTemplate() {
        return new KafkaTemplate<>(producerFactory());
    }

    // ---- Consumer -------------------------------------------------------

    @Bean
    public ConsumerFactory<String, String> consumerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "indexer-processor");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory() {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        factory.setConsumerFactory(consumerFactory());
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.setConcurrency(4);
        return factory;
    }

    // ---- Topic declarations (auto-created by broker admin client) -------

    // Bus 1
    @Bean public NewTopic ingestEvmBlocks() {
        return TopicBuilder.name(KafkaTopics.INGEST_EVM_BLOCKS).partitions(32).replicas(3).build();
    }
    @Bean public NewTopic ingestEvmTransactions() {
        return TopicBuilder.name(KafkaTopics.INGEST_EVM_TRANSACTIONS).partitions(64).replicas(3).build();
    }
    @Bean public NewTopic ingestEvmLogs() {
        return TopicBuilder.name(KafkaTopics.INGEST_EVM_LOGS).partitions(64).replicas(3).build();
    }
    @Bean public NewTopic ingestEvmTraces() {
        return TopicBuilder.name(KafkaTopics.INGEST_EVM_TRACES).partitions(32).replicas(3).build();
    }

    // Bus 2
    @Bean public NewTopic evmBlocksV1() {
        return TopicBuilder.name(KafkaTopics.EVM_BLOCKS_V1).partitions(32).replicas(3)
            .config("retention.ms", String.valueOf(7L * 24 * 3600 * 1000)).build();
    }
    @Bean public NewTopic evmAddressActivityV1() {
        return TopicBuilder.name(KafkaTopics.EVM_ADDRESS_ACTIVITY_V1).partitions(64).replicas(3)
            .config("retention.ms", String.valueOf(30L * 24 * 3600 * 1000)).build();
    }
    @Bean public NewTopic evmTransfersV1() {
        return TopicBuilder.name(KafkaTopics.EVM_TRANSFERS_V1).partitions(64).replicas(3)
            .config("retention.ms", String.valueOf(30L * 24 * 3600 * 1000)).build();
    }
    @Bean public NewTopic evmReorgsV1() {
        return TopicBuilder.name(KafkaTopics.EVM_REORGS_V1).partitions(8).replicas(3)
            .config("retention.ms", String.valueOf(30L * 24 * 3600 * 1000)).build();
    }
}
