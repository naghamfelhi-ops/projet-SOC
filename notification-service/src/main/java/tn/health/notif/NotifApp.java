package tn.health.notif;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 5e microservice : consomme les événements du broker et simule l'envoi de SMS / e-mails. */
@SpringBootApplication
public class NotifApp {
    public static void main(String[] args) { SpringApplication.run(NotifApp.class, args); }
}
