package product_verification_system.warehouse.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String UPLOAD_QUEUE = "product.upload.queue";
    public static final String UPLOAD_EXCHANGE = "product.upload.exchange";
    public static final String UPLOAD_ROUTING_KEY = "product.upload";

    public static final String UPLOAD_DLQ = "product.upload.dlq";
    public static final String UPLOAD_DLX = "product.upload.dlx";

    @Bean
    public Queue uploadDeadLetterQueue() {
        return QueueBuilder.durable(UPLOAD_DLQ).build();
    }

    @Bean
    public DirectExchange uploadDeadLetterExchange() {
        return new DirectExchange(UPLOAD_DLX);
    }

    @Bean
    public Binding uploadDlqBinding() {
        return BindingBuilder.bind(uploadDeadLetterQueue())
                .to(uploadDeadLetterExchange())
                .with(UPLOAD_ROUTING_KEY);
    }

    @Bean
    public Queue uploadQueue() {
        return QueueBuilder.durable(UPLOAD_QUEUE)
                .withArgument("x-dead-letter-exchange", UPLOAD_DLX)
                .withArgument("x-dead-letter-routing-key", UPLOAD_ROUTING_KEY)
                .build();
    }

    @Bean
    public DirectExchange uploadExchange() {
        return new DirectExchange(UPLOAD_EXCHANGE);
    }

    @Bean
    public Binding uploadBinding() {
        return BindingBuilder.bind(uploadQueue()).to(uploadExchange()).with(UPLOAD_ROUTING_KEY);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        return template;
    }
}
