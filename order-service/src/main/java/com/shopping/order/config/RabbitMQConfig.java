package com.shopping.order.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String PAYMENT_COMPLETED_KEY = "payment.completed";
    public static final String PAYMENT_FAILED_KEY = "payment.failed";
    public static final String PAYMENT_DLQ_KEY = "order.payment.result.dlq";

    @Bean
    public TopicExchange shoppingEventsExchange(
            @Value("${messaging.exchange:shopping.events.exchange}") String exchangeName) {
        return new TopicExchange(exchangeName, true, false);
    }

    @Bean
    public DirectExchange shoppingDeadLetterExchange(
            @Value("${messaging.dlx:shopping.events.dlx}") String dlxName) {
        return new DirectExchange(dlxName, true, false);
    }

    @Bean
    public Queue paymentResultQueue(
            @Value("${messaging.payment-result-queue:order.payment.result.queue}") String queueName,
            @Value("${messaging.dlx:shopping.events.dlx}") String dlxName) {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", dlxName)
                .withArgument("x-dead-letter-routing-key", PAYMENT_DLQ_KEY)
                .build();
    }

    @Bean
    public Queue paymentResultDeadLetterQueue(
            @Value("${messaging.payment-result-dlq:order.payment.result.dlq}") String dlqName) {
        return QueueBuilder.durable(dlqName).build();
    }

    @Bean
    public Binding paymentCompletedBinding(Queue paymentResultQueue, TopicExchange shoppingEventsExchange) {
        return BindingBuilder.bind(paymentResultQueue).to(shoppingEventsExchange).with(PAYMENT_COMPLETED_KEY);
    }

    @Bean
    public Binding paymentFailedBinding(Queue paymentResultQueue, TopicExchange shoppingEventsExchange) {
        return BindingBuilder.bind(paymentResultQueue).to(shoppingEventsExchange).with(PAYMENT_FAILED_KEY);
    }

    @Bean
    public Binding paymentDeadLetterBinding(Queue paymentResultDeadLetterQueue, DirectExchange shoppingDeadLetterExchange) {
        return BindingBuilder.bind(paymentResultDeadLetterQueue).to(shoppingDeadLetterExchange).with(PAYMENT_DLQ_KEY);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
